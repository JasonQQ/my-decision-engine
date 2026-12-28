# 架构设计说明

本文档说明决策引擎在“策略工程”和“决策执行”两条主线上的工程化设计、关键取舍以及已知边界。

## 1. 目标与约束

**目标**

- 策略可以安全地发布、校验、灰度到不同环境、回滚；每次执行都能追溯到具体版本与校验和。
- 决策执行可预测：输入有契约、规则执行有预算、失败有稳定语义、重试是幂等的。
- 运行时依赖尽量少、行为可观测、故障不静默。

**非目标（当前版本）**

- 不是完整的“策略编排 IDE / 低代码平台”。`entity` 下的变量超市、常量集、流程等是设计时模型，未接入运行时数据库。
- 不提供规则沙箱（DRL 可调用任意 JVM API）。策略发布被定位为受信任的高权限操作。
- 不提供多租户鉴权、配额与审计后台，这些应由 API Gateway / 独立管理面承担。

## 2. 整体结构（Ports & Adapters）

```
                 ┌──────────────────────────────────────────────┐
  HTTP / SDK ───▶│  decision-engine-api                        │
                 │  DecisionController / StrategyController     │
                 │  GlobalExceptionHandler / DTO                │
                 └──────────────────────┬───────────────────────┘
                                        │ calls
                 ┌──────────────────────▼───────────────────────┐
                 │  decision-engine-core · service              │
                 │  DecisionEngineService     (执行编排)         │
                 │  StrategyManagementService (发布/激活/回滚)   │
                 │  StrategyValidator / StrategyInputValidator  │
                 │  StrategyExecutor          (规则顺序与预算)   │
                 │  DecisionEngineMetrics                       │
                 └───┬──────────┬──────────┬──────────┬─────────┘
                     │          │          │          │
              port: RuleEngine  StrategyRegistry  DecisionOutcomeStore  RequestLock  DecisionEventPublisher  DecisionAsyncExecutor
                     │          │          │          │             │             │
             ┌───────▼──┐  ┌────▼──────┐  ┌▼────────┐ ┌▼──────┐ ┌──▼────────┐ ┌▼───────────┐
             │ Drools   │  │ Redis     │  │ Redis   │ │ Redis │ │ Kafka     │ │ ThreadPool │
             │ (Caffeine│  │ Registry  │  │ Outcome │ │ Lock  │ │ Publisher │ │ (有界队列)  │
             │ 缓存)     │  │ (Lua)     │  │ Store   │ │ (Lua) │ │ (best-eff)│ │            │
             └──────────┘  └───────────┘  └─────────┘ └───────┘ └───────────┘ └────────────┘
                  测试/开发时：memory/ 下的 InMemory* 适配器替换上述 Redis 实现
```

- `domain` 不依赖 Spring/Drools/Redis。
- `service` 只依赖 `port` 接口；适配器通过 `DecisionEngineConfiguration` 按 `decision.engine.infrastructure` 装配。
- API 层只做协议转换：DTO ↔ 领域对象、异常 → HTTP/错误码，不包含业务逻辑。

## 3. 领域模型（不可变值对象）

| 类型 | 作用 |
| --- | --- |
| `DecisionCommand` | 校验后的不可变执行请求：`requestId`、`projectId`、`environment`、输入（深拷贝且不可变）、调用方元数据。请求 ID 只允许 `[A-Za-z0-9_.:-]`，防止拼接 Redis key 时被注入。 |
| `DecisionOutcome` | 不可变结果：状态（`PROCESSING/SUCCESS/FAILED`）、结果 Map、错误码/脱敏消息、触发规则数、耗时、策略版本与 releaseId、时间戳。 |
| `StrategyDraft` | 设计态提交的草稿（版本、规则、输入契约、创建人）。 |
| `StrategyRelease` | 运行时不可变制品：`releaseId`、版本号、规则列表、输入契约、`sha256` 校验和、创建人/时间。 |
| `StrategyRule` | `code`、`name`、`type`（当前仅 `RULE`）、DRL 内容、优先级、是否启用。 |
| `InputVariable` / `VariableType` | 输入契约：必填、默认值、类型（STRING/INTEGER/DECIMAL/BOOLEAN/DATE/OBJECT）。 |
| `StrategyDeployment` | 一次激活/回滚的审计记录：deploymentId、环境、releaseId、版本、actor、时间。 |
| `ValidationProblem` | 字段级问题（`field` + `message`），校验失败一次性返回全部问题。 |
| `ErrorCode` | 稳定错误码枚举（见 README 错误码表）。 |

输入契约在 `StrategyInputValidator` 中落实：声明变量做类型校验与归一化（INTEGER→Integer，DECIMAL→Double，DATE→ISO-8601 字符串，OBJECT 原样），未声明字段透传以保持向前兼容。

## 4. 策略生命周期

```
POST /releases ──▶ StrategyValidator.validate(draft)
                    ├─ 结构校验（版本、必填、长度、唯一 code、类型、默认值类型 …）
                    └─ RuleEngine.compile(rule) 校验 DRL（带行列号的编译错误）
                   ──▶ checksum = sha256(canonical content)
                   ──▶ StrategyRegistry.addRelease(release)
                         Redis Lua: HEXISTS(version) → EXISTS(releaseId) → HSET + SET + SADD（同脚本原子）
POST /deployments ─▶ 检查 release 存在且属于 project
                   ──▶ StrategyRegistry.activate(deployment)
                         Redis Lua: 校验 release 存在 → RPUSH 历史 + LTRIM(200) + SET active
POST /rollback ────▶ 读取 active + history
                   ──▶ 从最新开始找“releaseId != active.releaseId”的第一个条目
                   ──▶ 追加一条新 deployment 指向旧版本（历史只增不改）
```

要点：

- **发布即编译**：`createRelease` 通过校验后，运行期不会遇到首次编译失败（缓存被驱逐后会按同一内容重建，并复用同一 releaseId 的 KieModule）。
- **版本唯一**：`(projectId, version)` 唯一；`StrategyRegistry.addRelease` 负责原子约束，冲突返回 `409 STRATEGY_VERSION_EXISTS`。
- **环境隔离**：部署按 `(projectId, environment)` 独立维护激活指针与历史。
- **回滚是追加**：没有“删除/覆盖历史”，任何一次环境变更都能完整审计；反复回滚会在历史里形成 A→B→A→B 的记录。
- **激活时校验版本归属**：不能把项目 A 的 release 激活到项目 B。

## 5. 执行编排（`DecisionEngineService`）

### 5.1 同步执行

```
validate command
  ↓
terminalReplay?  ── 命中已终态结果 → 直接返回（幂等重放，不计入新决策）
  ↓ 未命中
tryAcquire(requestLock, lease) ── 失败 → 409 DECISION_IN_PROGRESS
  ↓
再次 terminalReplay（拿到锁后再检查，避免竞争窗口）
  ↓
prepare: activeDeployment(project, env) → findRelease → 输入校验/归一化
  ↓
run: StrategyExecutor.execute(release, input)
       └─ 失败被转换为 FAILED 结果（错误码 + 脱敏消息），不向 API 抛内部异常
  ↓
persistAndPublish: outcomeStore.save(outcome, outcomeTtl) → metrics → eventPublisher.publish(best-effort)
  ↓
finally: lock.release()
```

### 5.2 异步执行

```
submitAsync: 校验 → 幂等重放 → 锁 → 再次重放 → prepare（同步失败立刻返回 4xx）
           → 保存 PROCESSING 结果
           → asyncExecutor.execute(worker)   // 有界线程池，拒绝 → 429 + 删除 PROCESSING + 释放锁
           → 返回 PROCESSING（202）
worker:    run(prepared) → 保存终态 → 发布事件 → finally 释放锁
```

- 提交时即解析并**固定** release：worker 执行的一定是提交时激活的那个版本，不会被并发激活切换。
- 异步请求的资源上限：`corePoolSize/maxPoolSize/queueCapacity` 可配；队列满抛 `ASYNC_CAPACITY_EXCEEDED`（429），不无限堆积。
- 若 worker 异常/进程崩溃：锁租约到期后可重试（同 requestId 的 `PROCESSING` 记录允许在拿到锁后重新提交/执行）；`PROCESSING` 记录最终由 TTL 回收。

### 5.3 幂等与并发控制

`requestId` 是唯一幂等键（调用方提供；SDK 可自动生成）。

- 已存在终态（`SUCCESS`/`FAILED`）→ 原样返回，不重新执行；
- 已存在但属于不同 project/environment → `409 IDEMPOTENCY_CONFLICT`（防止 key 撞车导致结果串号）；
- 正在执行（锁被占用）→ `409 DECISION_IN_PROGRESS`；
- 锁为 Redis `SET NX PX`，释放用 Lua 比对 token（`get == token` 才 `del`），避免租约过期后误删新持有者的锁；
- 幂等记录与锁都带 TTL：`outcome-ttl`（默认 24h）和 `request-lock-lease`（默认 5m，需大于最坏执行时间）。

> 语义：同步接口在“结果已保存、锁已释放”后返回；若 Redis 保存失败则以 503 失败，客户端可用同一 requestId 重试（重试幂等由存储中的结果保证）。

## 6. 规则执行工程化

### 6.1 编译缓存

- key = `sha256(ruleCode + "\n" + normalisedDrl)`（不是 `hashCode()`，避免哈希碰撞导致执行错误规则）。
- 每条规则使用 **唯一 Drools ReleaseId**（由指纹派生）。原实现使用默认 ReleaseId，Drools 以 ReleaseId 维护 KieModule 仓库，多个不同规则会复用到第一个 KieModule。
- Caffeine `maximumSize` + `expireAfterAccess` 双重上限；驱逐时 `KieRepository.removeKieModule(releaseId)` 释放模块。
- 若同一内容在驱逐后再次编译，先检查 KieRepository 是否已有同 ReleaseId 模块，存在则直接复用，避免 Drools 拒绝重复 ReleaseId。
- 规则可以是完整 DRL（含 `package`）或片段（自动补 `package com.decision.engine.rules; import java.util.Map; import java.util.HashMap;`）。

### 6.2 执行

- 每次执行 `newKieSession()`，finally `dispose()`；事实 Map 经过**可变深拷贝**后插入，调用方输入与并发请求互不影响。
- `fireAllRules(maxFirings)` 的返回值达到上限即视为超限 → `RULE_LIMIT_EXCEEDED`（失败结果）。
- `StrategyExecutor` 按 `priority` 降序（相同则 `code` 升序）依次执行启用的规则，共享同一 fact Map；**总预算**跨规则累计（`execution.max-firings`），避免多条规则叠加导致无界执行。
- `RuleEngine.execute` 捕获异常并包装为 `RuleExecutionException(ruleCode, ...)`；对外错误消息只保留规则 code，内部细节只进日志。
- 没有硬执行超时：触发次数上限是主要护栏；如规则可能阻塞（如调用外部系统），应放在独立 worker/隔离进程。

### 6.3 发布前校验

`StrategyValidator` 一次收集全部问题：版本格式、projectId、createdBy、规则数上限、规则 code 格式/唯一、类型、内容非空/长度、至少一条启用规则、输入变量 code 格式/唯一/类型/默认值可归一化、DRL 编译（逐个启用规则调用 `RuleEngine.compile`，错误带行列号，字段为 `rules[<ruleCode>].content`）。

## 7. 存储设计

### 7.1 Redis key（前缀 `decision.engine.key-prefix`，默认 `decision-engine`）

```
{prefix}:outcome:{requestId}                       JSON DecisionOutcome，TTL = outcome-ttl
{prefix}:lock:request:{requestId}                  string token，PX = request-lock-lease
{prefix}:strategy:release:{releaseId}              JSON StrategyRelease（永久）
{prefix}:strategy:project:{projectId}:versions     hash version -> releaseId
{prefix}:strategy:project:{projectId}:releases     set releaseId
{prefix}:strategy:active:{projectId}:{env}         JSON active StrategyDeployment
{prefix}:strategy:history:{projectId}:{env}        list JSON StrategyDeployment（旧→新，最多 200）
```

- `addRelease` Lua：`HEXISTS version`→0 冲突；`EXISTS release`→-1 冲突；否则 `HSET + SET + SADD`。
- `activate` Lua：校验 release 存在 → `RPUSH history` + `LTRIM -200` + `SET active`。
- 请求锁释放 Lua：token 匹配才删除。
- JSON 序列化使用 Spring Boot 的 `ObjectMapper`（JavaTime 模块）；`JsonRoundTripTest` 覆盖领域对象往返。

### 7.2 内存适配器

`InMemory*` 实现用于单元测试和单机开发，行为与 Redis 版本保持一致（包括 TTL、锁 token、版本唯一/回滚历史），但**不跨进程**。由 `decision.engine.infrastructure=memory` 选择。

### 7.3 设计时模型

`core.entity` 中的 JPA 实体仍保留 `javax.persistence` 注解（仅依赖 `jakarta.persistence-api`，**不引入 JPA 运行时/Hibernate/H2**），运行时不会自动建表。这样：
- 决策服务可以无状态水平扩展，启动不依赖数据库；
- 设计时模型可被独立的编排服务持久化（建议加 Flyway 迁移）。
修复点：`BaseEntity` 改用 `@PrePersist/@PreUpdate` 填充时间（原 `AuditingEntityListener` 需要未开启的 `@EnableJpaAuditing`）；实体改用 `@Getter/@Setter` + `@EqualsAndHashCode(of="id")`，避免 `@Data` 对懒加载集合生成 equals/hashCode；`ConstantDefinition.group` 映射到 `const_group` 列避开 SQL 保留字。

## 8. 失败模型

| 层 | 失败 | 处理 |
| --- | --- | --- |
| API/命令 | 非法 requestId、缺字段、格式错误 | `InvalidDecisionRequestException` → 400 `INVALID_REQUEST` |
| 输入契约 | 缺必填、类型不符、数量超限 | `InputValidationException`（带 problems）→ 400 |
| 策略 | 未激活、版本不存在、版本冲突、无回滚目标 | 404 / 409 |
| 规则编译（发布） | DRL 语法/语义错误 | 400 `STRATEGY_VALIDATION_FAILED` + problems |
| 规则执行 | consequence 抛异常、触发次数超限 | 写入 `FAILED` outcome（`RULE_EXECUTION_FAILED` / `RULE_LIMIT_EXCEEDED`），同步接口仍 200 |
| 基础设施 | Redis 不可用 | `InfrastructureUnavailableException` → 503；日志记录原始原因 |
| 未预期 | 其他异常 | 500 `INTERNAL_ERROR`，响应隐藏细节，日志带 requestId |
| 事件发布 | Kafka 失败/超时 | 吞掉 + 指标 + 日志；不影响决策结果 |

规范：任何内部异常消息都不直接返回给调用方（除领域校验消息与受控的规则 code）；错误码属于公共契约。

## 9. 可观测性

- Micrometer 指标（`DecisionEngineMetrics`）：决策计数/耗时（按 status、environment）、失败按 `error_code`、幂等重放、锁冲突、异步拒绝、事件发布失败、校验失败按 kind。标签不包含 requestId/projectId，避免高基数。
- 日志：关键路径带 requestId、releaseId、ruleCode；响应不泄露内部细节；`logging.pattern.console` 预留 `%X{requestId}`。
- Actuator：`health,info,metrics,prometheus`，health probes 已启用，`show-details=never` 防拓扑泄露。
- OpenAPI 3：springdoc（`/swagger-ui.html`、`/v3/api-docs`），按“决策执行”“策略工程”分组。

## 10. SDK 设计

- 无 Spring 依赖，仅 `jackson-databind` + `slf4j-api`（移除对 core、spring-web 的依赖）。
- `java.net.http.HttpClient`：连接超时来自 `connectTimeout`，单请求超时来自 `readTimeout`；对连接失败、429、500/502/503/504 指数退避重试（`retryInterval * 2^n`，上限 10s）；4xx（除 429）不重试。
- 所有请求都携带 requestId，因此重试可以被服务端幂等去重。
- `DecisionEngineSdkException` 带 `httpStatus`、`errorCode`；传输失败为 `TRANSPORT_ERROR`。
- `DecisionResult` 为类型化结果模型；`awaitDecisionResult(requestId, timeout, pollInterval)` 轮询直到终态。
- 构造时 `SdkConfig.validate()` 立刻校验 URL、超时、版本号、环境格式。

## 11. 已知边界与后续演进

1. **Redis Cluster**：`addRelease`（版本 hash + release key + release set）与 `activate`（active + history + release key）使用多 key Lua 脚本。standalone/Sentinel 没问题；Redis Cluster 要求同一脚本的 key 在同一 hash slot。演进方式：所有 key 增加 `{decision-engine:<projectId>}` hash tag，并让 release key 也包含 projectId（接口 `findRelease` 相应调整），或在 Cluster 上改用单 key/事务实现。
2. **事件不丢**：Kafka 发布是 best-effort，不在事务内。需要 at-least-once 时引入 outbox 表/流 + 消费端按 `eventId` 去重。
3. **规则沙箱/硬超时**：没有安全沙箱与线程级强制超时；仅触发次数预算 + 独立 KieSession。不可信规则需容器级隔离。
4. **设计时模型未接入持久化**：`entity` 仅作为模型；没有 Repository/迁移脚本/管理端 UI。
5. **Conductor 模块**：作为可选集成保留，修复了客户端 URL 未生效、任务名判断、类型转换与依赖新 API 等问题；工作流定义需由使用方注册到 Conductor，不属于主运行时链路。
6. **中间件真实集成测试**：Redis/Kafka 适配器目前通过代码审查 + JSON 往返测试保障，尚未接 Testcontainers；建议在具备 Docker 的 CI 环境补充。
7. **限流**：只有异步容量的背压（429）；同步入口的限流、熔断由网关/基础设施承担。

## 12. 生产检查清单

- [ ] `decision.engine.infrastructure=redis`，Redis 具备持久化/高可用/鉴权，网络隔离，监控内存与延迟
- [ ] `key-prefix` 按环境/租户区分（多环境共用 Redis 时）
- [ ] `request-lock-lease` > 最坏规则执行时间；`outcome-ttl` 满足结果查询与幂等窗口要求
- [ ] Kafka（如需）启用，topic 预创建、副本数≥2，消费端按 `eventId`/`requestId` 去重
- [ ] 策略发布 API 仅内网/管理员可达；网关鉴权、审计；不要公网开放 `/api/v1/strategies/**`
- [ ] 配置 `server.shutdown=graceful`、合理的 Tomcat 线程数、JVM 容器内存参数
- [ ] 监控 `decision_engine_decisions_total`、`decision_engine_decision_failures_total`、async rejected、lock conflicts、事件发布失败
- [ ] 压测验证规则触发预算、异步队列容量与 Redis 连接数
- [ ] 备份/恢复策略注册表（Redis AOF/RDB），并演练一次版本回滚
- [ ] 若使用 Redis Cluster：先按第 11.1 节改造 hash tag 并做集成测试
- [ ] CI 中补充 Redis/Kafka Testcontainers 集成测试
