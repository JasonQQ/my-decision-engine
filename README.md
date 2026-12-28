# 决策引擎 (Decision Engine)

基于 **Java 17 + Spring Boot 2.7 + Drools 8 + Redis + Kafka(可选)** 的决策引擎，覆盖“策略工程 → 版本发布 → 环境激活 → 决策执行 → 结果/事件输出”的完整生命周期，并针对生产环境做了工程化加固。

- 策略版本不可变、可校验、可审计、可回滚
- 决策请求以 `requestId` 幂等，重复请求不重复执行
- 规则编译缓存有界（SHA-256 内容寻址），规则执行有触发次数上限
- 同步/异步执行、有界异步队列、失败语义清晰、错误码稳定
- Micrometer 指标 + Actuator + OpenAPI 3 文档 + 结构化日志
- SDK 采用 JDK HttpClient，超时/重试真实生效

> 详细设计说明见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 1. 之前的问题 & 本次改造要点

| 原实现问题 | 现在 |
| --- | --- |
| 应用无法启动：`RedisTemplate<String,Object>` 没有对应 Bean | 统一使用 `StringRedisTemplate` + 显式 Jackson 序列化，配置见 `DecisionEngineConfiguration` |
| 决策逻辑硬编码“贷款审批”，没有真正的策略执行 | 删除硬编码逻辑；决策只执行已发布并激活的策略版本 |
| 无策略发布/激活/回滚能力，只有空壳实体 | 新增 `StrategyManagementService` + 策略管理 API，发布前做结构校验和 DRL 编译校验 |
| Drools 缓存以 `hashCode()` 为键、无上限、默认 ReleaseId 导致 KieModule 复用错误 | SHA-256 内容指纹 + Caffeine 有界缓存 + 每条规则唯一 ReleaseId + 驱逐时清理 KieModule |
| 返回值里的 `requestId` 是引擎自己生成的，与调用方不一致 | 以调用方 `requestId` 为幂等键并原样保存/返回 |
| 异步执行提交后无法按调用方 `requestId` 查到结果 | `submitAsync` 先持久化 `PROCESSING`，worker 完成后更新为终态；同一个 `requestId` 可查询 |
| 所有异常都被吞成 HTTP 400 / 500 文本 | 领域异常 → 稳定错误码 + 正确 HTTP 状态码；内部细节只进日志 |
| SDK 的 `connectTimeout/readTimeout/maxRetries` 配置完全未使用 | 基于 JDK `HttpClient` 重写，超时、指数退避重试、错误模型均生效 |
| Redis 是“随便写”的工具类，异常语义混乱 | 端口/适配器分层；Redis 适配器使用 Lua 保证版本唯一性与激活原子性，带 token 的锁释放 |
| JPA 实体直接进入运行时链路，还依赖 `create-drop` 内存库 | 运行时不需要关系型数据库：策略版本存放在 Redis；`entity` 保留为设计时策略工程模型 |
| Springfox 3 与 Spring Boot 2.7 不兼容、默认暴露内部错误 | 换成 springdoc-openapi 1.7；所有错误响应统一为 `DecisionResponse` |

---

## 2. 模块结构

```
my-decision-engine/
├── decision-engine-core/        # 领域模型、端口、应用服务、Redis/Kafka/Drools 适配器、配置
│   ├── domain/                  # 不可变值对象、错误码、领域异常
│   ├── port/                    # RuleEngine / StrategyRegistry / OutcomeStore / RequestLock / EventPublisher
│   ├── service/                 # DecisionEngineService、StrategyManagementService、校验器、指标
│   ├── infrastructure/
│   │   ├── drools/              # DroolsRuleEngine（有界编译缓存、执行预算）
│   │   ├── redis/               # 结果存储、请求锁、策略注册表（Lua 脚本）
│   │   ├── memory/              # 测试/单机开发用内存适配器
│   │   ├── kafka/               # 决策完成事件（best-effort、版本化信封）
│   │   └── async/               # 有界线程池（拒绝时 429）
│   ├── config/                  # DecisionEngineProperties + 装配
│   └── entity/                  # 策略工程设计时模型（变量/常量/流程/策略包，见第 7 节）
├── decision-engine-api/         # REST API、DTO、统一异常处理、OpenAPI
├── decision-engine-sdk/         # 轻量 Java SDK（无 Spring 依赖）
└── decision-engine-conductor/   # 可选：Conductor 工作流集成
```

依赖方向：`api → core`，`sdk` 不依赖 core/Spring（仅 Jackson + slf4j）；`core` 内部 `service → port ← infrastructure`。

---

## 3. 快速开始

环境要求：JDK 17+、Maven 3.8+（仓库自带 `mvnw`）；Redis 6+；Kafka 可选。

```bash
# 1) 启动依赖（Redis / Zookeeper / Kafka）
docker compose up -d redis zookeeper kafka

# 2) 构建 + 全量测试
./build.sh                       # 等价于 ./mvnw -B clean verify

# 3) 启动 API（默认 redis 基础设施，端口 8080）
java -jar decision-engine-api/target/decision-engine-api-1.0.0.jar
```

本地无 Redis 体验（内存适配器，仅单实例、进程重启数据丢失，**不能用于生产**）：

```bash
java -jar decision-engine-api/target/decision-engine-api-1.0.0.jar --spring.profiles.active=memory
```

`memory` profile 会启用内存适配器、关闭 Kafka 与 Redis 健康检查（状态不跨实例、重启即丢失）。

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- 健康检查: <http://localhost:8080/actuator/health>（含 liveness/readiness probes）
- Prometheus 指标: <http://localhost:8080/actuator/prometheus>

---

## 4. 使用示例：策略工程 → 激活 → 执行

### 4.1 创建策略版本（发布前校验并编译）

```bash
curl -s -X POST http://localhost:8080/api/v1/strategies/1/releases \
  -H 'Content-Type: application/json' -d '{
  "version": "1.0.0",
  "name": "Loan approval",
  "createdBy": "alice",
  "inputVariables": [
    {"code": "age",    "type": "INTEGER", "required": true},
    {"code": "income", "type": "DECIMAL", "required": true}
  ],
  "rules": [
    {
      "code": "loan_rules",
      "name": "Loan approval rules",
      "type": "RULE",
      "content": "rule \"approve_loan\"\nwhen\n    $map : Map()\n    eval(((Number) $map.get(\"age\")).intValue() >= 18)\n    eval(((Number) $map.get(\"income\")).doubleValue() >= 30000)\nthen\n    $map.put(\"loanApproved\", true);\n    $map.put(\"interestRate\", ((Number) $map.get(\"income\")).doubleValue() >= 60000 ? 3.5 : 4.5);\nend"
    }
  ]
}'
```

- 返回 `201` 和不可变的 `StrategyRelease`（包含 `releaseId`、`checksum`）。
- 校验失败返回 `400` + `STRATEGY_VALIDATION_FAILED` + 字段级 `errors`，不会落库。
- 可以先调用 `POST /api/v1/strategies/{projectId}/validate` 只校验不落库。

### 4.2 激活到环境

```bash
# RELEASE_ID 取自上一步响应
curl -s -X POST http://localhost:8080/api/v1/strategies/1/deployments \
  -H 'Content-Type: application/json' \
  -d '{"releaseId":"'"$RELEASE_ID"'","environment":"prod","actor":"alice"}'
```

### 4.3 同步执行（`requestId` 幂等）

```bash
curl -s -X POST http://localhost:8080/api/v1/decision/execute/1 \
  -H 'Content-Type: application/json' -d '{
  "requestId": "loan-request-001",
  "environment": "prod",
  "inputParams": {"age": 25, "income": 50000}
}'
```

响应：

```json
{
  "requestId": "loan-request-001",
  "projectId": 1,
  "environment": "prod",
  "status": "SUCCESS",
  "result": {"age": 25, "income": 50000.0, "loanApproved": true, "interestRate": 4.5},
  "errorCode": null,
  "errorMessage": null,
  "errors": null,
  "firedRules": 1,
  "durationMs": 2,
  "strategyReleaseId": "…",
  "strategyVersion": "1.0.0",
  "responseTime": "2026-01-01T00:00:00Z"
}
```

- 用同一个 `requestId` 重试会直接返回已存储的结果，不会再次执行规则；
- 同一 `requestId` 用于不同 `projectId` 或 `environment` 会得到 `409 IDEMPOTENCY_CONFLICT`；
- 并发重复请求由 per-requestId 分布式锁串行化：未完成时得到 `409 DECISION_IN_PROGRESS`。

### 4.4 异步执行 + 轮询

```bash
curl -s -X POST http://localhost:8080/api/v1/decision/execute-async/1 \
  -H 'Content-Type: application/json' \
  -d '{"requestId":"loan-request-002","inputParams":{"age":30,"income":80000}}'
# => 202 {"requestId":"loan-request-002","status":"PROCESSING", ...}

curl -s http://localhost:8080/api/v1/decision/result/loan-request-002
# => 200，status 为 PROCESSING / SUCCESS / FAILED
```

### 4.5 回滚

```bash
curl -s -X POST 'http://localhost:8080/api/v1/strategies/1/rollback?environment=prod&actor=ops'
```

回滚会**追加**一条指向“上一个不同版本”的部署记录并更新激活指针，不修改历史。

---

## 5. API 一览

### 决策

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/decision/execute/{projectId}` | 同步执行；`requestId` 幂等 |
| POST | `/api/v1/decision/execute-async/{projectId}` | 异步提交：新请求 `202 PROCESSING`；已完成的 `requestId` 重放返回 `200` + 终态 |
| GET | `/api/v1/decision/result/{requestId}` | 查询结果（含 `PROCESSING` / `FAILED`）；不存在或过期 `404` |
| GET | `/api/v1/decision/health` | 轻量存活探针 |

### 策略工程

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/strategies/{projectId}/releases` | 创建不可变版本（校验 + 编译） |
| GET | `/api/v1/strategies/{projectId}/releases` | 版本列表（新→旧） |
| GET | `/api/v1/strategies/releases/{releaseId}` | 版本详情 |
| POST | `/api/v1/strategies/{projectId}/validate` | 仅校验草稿 |
| POST | `/api/v1/strategies/{projectId}/deployments` | 激活版本到环境（`releaseId`/`environment`/`actor`） |
| GET | `/api/v1/strategies/{projectId}/deployments/active?environment=` | 当前激活部署 |
| GET | `/api/v1/strategies/{projectId}/deployments?environment=` | 部署历史（旧→新） |
| POST | `/api/v1/strategies/{projectId}/rollback?environment=&actor=` | 回滚到上一不同版本 |

### 错误响应 & 错误码

错误响应统一为 `DecisionResponse`（`status: "FAILED"`、`errorCode`、`errorMessage`、可选 `errors[]`），不包含内部堆栈信息。

| HTTP | 错误码 | 触发场景 |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` / `INPUT_VALIDATION_FAILED` / `STRATEGY_VALIDATION_FAILED` | 请求体、输入契约或策略草稿校验失败 |
| 404 | `STRATEGY_NOT_FOUND` / `STRATEGY_RELEASE_NOT_FOUND` / `DECISION_RESULT_NOT_FOUND` | 未激活策略 / 版本不存在 / 结果不存在或过期 |
| 409 | `STRATEGY_VERSION_EXISTS` / `NO_ROLLBACK_TARGET` / `DECISION_IN_PROGRESS` / `IDEMPOTENCY_CONFLICT` | 版本冲突、无可回滚版本、请求处理中、幂等键复用 |
| 422 | `RULE_COMPILATION_FAILED` | 已校验版本在极少数情况下编译失败 |
| 429 | `ASYNC_CAPACITY_EXCEEDED` | 异步线程池/队列已满（背压） |
| 503 | `INFRASTRUCTURE_UNAVAILABLE` | Redis 不可用等基础设施故障（可重试） |
| 500 | `INTERNAL_ERROR` | 未预期内部错误 |
| 200 | `status: "FAILED"` + `RULE_EXECUTION_FAILED` / `RULE_LIMIT_EXCEEDED` | 规则执行失败或超过触发次数上限（决策已执行，失败结果会存储并可查询/回放） |

> 同步执行时，规则执行失败会以 `200 + status=FAILED + errorCode` 返回（同时持久化并发布事件）；
> 参数/策略类错误走 4xx。异步执行的所有失败都落在结果存储里，通过轮询查看。

---

## 6. 配置

所有运行期配置都在 `decision.engine` 前缀下，类型安全绑定（`DecisionEngineProperties`）。主要项（默认值见 [application.yml](decision-engine-api/src/main/resources/application.yml)）：

| 配置项 | 默认 | 说明 |
| --- | --- | --- |
| `decision.engine.infrastructure` | `redis` | `redis` 或 `memory`（内存适配器仅用于测试/单机） |
| `decision.engine.key-prefix` | `decision-engine` | Redis key 命名空间前缀 |
| `decision.engine.default-environment` | `prod` | 请求未指定 environment 时使用 |
| `decision.engine.outcome-ttl` | `24h` | 结果/幂等记录保留时间 |
| `decision.engine.request-lock-lease` | `5m` | 请求锁租约（必须大于最坏执行时间） |
| `decision.engine.max-input-entries` | `200` | 输入参数顶层条目上限 |
| `decision.engine.drools.cache-size` | `100` | 编译规则缓存条数上限 |
| `decision.engine.drools.cache-ttl` | `1h` | 编译规则空闲过期时间 |
| `decision.engine.execution.max-firings` | `10000` | 单次决策内所有规则的触发次数总预算 |
| `decision.engine.validation.*` | 200 / 100000 / 500 | 规则数 / 单规则内容长度 / 输入变量数上限 |
| `decision.engine.async.*` | 4 / 8 / 200 / 30s | 核心线程数 / 最大线程数 / 队列长度 / 关闭等待 |
| `decision.engine.kafka.enabled` | `true` | 是否发布决策完成事件（可选依赖） |
| `decision.engine.kafka.topic` | `decision.result` | 决策结果事件主题 |

环境变量：`REDIS_HOST`、`REDIS_PORT`、`KAFKA_BOOTSTRAP_SERVERS`、`SERVER_PORT`、`DECISION_ENGINE_INFRASTRUCTURE`、`DECISION_ENGINE_KEY_PREFIX`、`DECISION_ENGINE_DEFAULT_ENVIRONMENT`、`DECISION_ENGINE_KAFKA_ENABLED` 等。

Kafka 生产者已启用 `acks=all` + `enable.idempotence=true`，并设置 `max.block.ms=1000`，避免 Kafka 故障时阻塞请求线程。

---

## 7. 策略工程模型说明

- **设计时模型（`core.entity`）**：`StrategyProject` / `VariableDefinition`（变量超市）/ `ConstantDefinition` / `VariableSet` / `StrategyFlow` / `FlowStep` / `StrategyLogic` / `StrategyPackage`，用于策略编排 UI、变量定义等设计态。
  它们已修复 `@Data` 生成的 equals/hashCode 误用懒加载集合、审计时间依赖未启用的 Spring Data Auditing、`group` 保留字列名等问题。
- **运行时制品（`StrategyRelease`）**：不可变、带版本号和 `sha256` 校验和，包含按优先级执行的 `StrategyRule` 列表与类型化 `InputVariable` 契约。
  发布即校验（结构 + DRL 编译），激活/回滚通过不可变部署记录管理。

运行时链路**不依赖关系型数据库**：发布版本、部署历史与激活指针都存在 Redis 中。
若要持久化设计时模型，应由独立的策略编排服务使用 JPA 实体与数据库迁移工具（如 Flyway）完成，不与决策运行时耦合。

---

## 8. 可观测性

- 日志：`requestId` 写入日志 MDC（`%X{requestId}` 可扩展），错误日志保留完整堆栈，API 响应只暴露脱敏消息。
- Micrometer 指标（`/actuator/prometheus`）：
  - `decision_engine_decisions_total{status,environment}`
  - `decision_engine_decision_duration{status,environment}`
  - `decision_engine_decision_failures_total{error_code}`
  - `decision_engine_idempotent_replays_total`
  - `decision_engine_lock_conflicts_total`
  - `decision_engine_async_rejected_total`
  - `decision_engine_events_publish_failures_total`
  - `decision_engine_validation_failures_total{kind}`
- 健康检查：Actuator health + liveness/readiness probes；`management.endpoint.health.show-details=never` 避免泄露拓扑信息。

---

## 9. 生产运行建议

1. **Redis 是运行时的强依赖**：结果/幂等记录、请求锁、策略注册表都依赖它。请使用带持久化/高可用的 Redis（主从/Sentinel），设置合理密码与网络隔离；不可用时接口返回 `503 INFRASTRUCTURE_UNAVAILABLE`。
   - 当前 Redis 适配器使用多 key Lua 脚本，面向 standalone/Sentinel；**Redis Cluster 需为相关 key 增加同槽 hash tag**（见设计文档“已知边界”）。
2. **Kafka 是可选、best-effort 的事件通道**：失败只记日志与指标，不影响决策结果；若需要“事件不丢”，后续可演进为 Outbox 模式（当前未实现）。
3. **策略发布/激活属于高权限操作**：DRL 可以在 JVM 内执行任意 Java 代码。生产环境必须把 `/api/v1/strategies/**` 放在鉴权网关/内网之后，只允许受信任的策略管理员访问；不要直接暴露公网。当前模块不内置认证，建议由 API Gateway/Service Mesh 统一处理。
4. **多副本部署**：`infrastructure=redis` 时幂等、锁、策略注册表天然跨实例共享；不要在生产使用 `memory`。
5. **优雅停机**：已开启 `server.shutdown=graceful` 与异步线程池优雅关闭（`await-termination-seconds`）。
6. **规则执行安全边界**：每次执行使用独立 KieSession 与事实深拷贝；触发次数有全局预算（默认 10000）；规则编译失败在发布阶段拦截。**当前没有硬性的执行超时/进程隔离**，用于“半可信”规则；若要运行完全不可信的规则，请使用独立 worker/容器并设置资源配额。
7. **容量**：异步队列满返回 429，不会无限堆积；同步执行线程数由 Web 容器线程池决定，请结合压测设置 Tomcat `threads.max` 与规则触发预算。
8. **测试**：`./mvnw clean verify` 覆盖 89 个用例，包括核心单元测试、SDK 对本地 HttpServer 的测试、以及一个真实 HTTP 全链路集成测试（内存适配器）。
   Redis/Kafka 适配器（Lua 脚本与真实序列化）目前没有真实中间件集成测试，建议在具备 Docker 的 CI 中用 Testcontainers 补充。

---

## 10. SDK 使用

```xml
<dependency>
  <groupId>com.decision.engine</groupId>
  <artifactId>decision-engine-sdk</artifactId>
  <version>1.0.0</version>
</dependency>
```

```java
SdkConfig config = SdkConfig.builder()
    .apiUrl("https://decision.example.com")
    .connectTimeout(2000)
    .readTimeout(5000)
    .maxRetries(2)          // 仅对连接失败/429/5xx 重试，同一 requestId 保证幂等
    .retryInterval(200)
    .authToken("...")       // 可选：Authorization: Bearer ...
    .defaultEnvironment("prod")
    .build();

try (DecisionEngineSdk sdk = new DecisionEngineSdk(config)) {
    // 同步（内部生成 requestId）
    Map<String, Object> output = sdk.executeDecision(1L, Map.of("age", 25, "income", 50000));

    // 同步 + 调用方幂等键（重试安全）
    Map<String, Object> replay = sdk.executeDecision(
        1L, "loan-request-001", Map.of("age", 25, "income", 50000));

    // 异步 + 等待终态
    String requestId = sdk.executeDecisionAsync(1L, Map.of("age", 30, "income", 80000));
    DecisionResult result = sdk.awaitDecisionResult(requestId, Duration.ofSeconds(10));
    if (result.isSuccess()) {
        Map<String, Object> data = result.result();
    } else {
        String errorCode = result.errorCode();   // e.g. RULE_EXECUTION_FAILED
    }
}
```

SDK 只依赖 Jackson 与 slf4j，线程安全可复用；`DecisionEngineSdkException` 带有 `httpStatus` 与 `errorCode`（传输失败时 `httpStatus == null`、`errorCode == "TRANSPORT_ERROR"`）。

---

## 11. 开发与验证

```bash
./mvnw clean verify                 # 全量构建 + 测试（89 tests）
./mvnw -pl decision-engine-core test
./mvnw -pl decision-engine-sdk test
./mvnw -pl decision-engine-api -am test
```

- `decision-engine-api` 的 `DecisionEngineApiIntegrationTest` 会以 `memory` 基础设施和 `kafka.enabled=false` 启动真实 HTTP 服务，覆盖发布→激活→同步/异步执行→幂等→回滚→Actuator/OpenAPI。
- CI 见 `.github/workflows/ci.yml`（JDK 17 + Maven wrapper）。

---

## 12. 许可证

- MIT License
- 项目主页: <https://github.com/JasonQQ/my-decision-engine>
