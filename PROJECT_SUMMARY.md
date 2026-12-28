# 项目概览

决策引擎（Decision Engine）：Java 17 + Spring Boot 2.7 + Drools 8 + Redis + Kafka(可选) 的策略工程与决策执行平台。

> 本文档已被重构后的 [README](README.md) 与 [架构设计](docs/ARCHITECTURE.md) 取代。
> 早期版本中“内置贷款硬编码逻辑 / JPA + H2 运行时 / Springfox / 未生效的 SDK 超时”等描述与当前实现不符，请以 README 与 docs 为准。

## 当前主线能力

- **策略工程**：不可变策略版本（校验 + DRL 编译 + checksum）、类型化输入契约、环境激活、追加式回滚与审计。
- **决策执行**：调用方 `requestId` 幂等、分布式 per-request 锁、同步/异步执行、有界触发预算、失败结果持久化。
- **运行时基础设施**：Redis 存策略版本/部署/结果/锁（Lua 保证原子性），Kafka 发布 best-effort 完成事件，内存适配器供测试使用。
- **可观测性**：Micrometer 指标、Actuator 健康检查、OpenAPI 3（springdoc）、结构化日志。
- **SDK**：JDK HttpClient 实现，真实超时与指数退避重试，类型化结果与错误模型。

## 模块

| 模块 | 说明 |
| --- | --- |
| `decision-engine-core` | 领域模型、端口、应用服务、Drools/Redis/Kafka/内存适配器、配置 |
| `decision-engine-api` | REST API、策略管理接口、统一异常处理、Actuator/OpenAPI |
| `decision-engine-sdk` | 轻量 Java SDK（无 Spring 依赖） |
| `decision-engine-conductor` | 可选 Conductor 工作流集成 |

构建与测试：`./mvnw clean verify`（当前 89 个测试）。
