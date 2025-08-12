# 决策引擎使用示例

## 概述

决策引擎是一个基于Drools规则引擎的智能决策系统，支持复杂的业务规则处理、异步执行和结果缓存。

## 基本功能演示

### 1. 贷款审批决策示例

#### 输入参数
```json
{
  "age": 25,
  "income": 50000,
  "creditScore": 750
}
```

#### 决策结果
```json
{
  "age": 25,
  "income": 50000,
  "creditScore": 750,
  "loanApproved": true,
  "interestRate": 3.5,
  "maxAmount": 500000
}
```

### 2. 业务规则说明

决策引擎内置了以下业务规则：

- **年龄要求**: 申请人必须年满18岁
- **收入要求**: 年收入不低于30,000
- **信用评分**: 信用评分不低于650
- **利率计算**: 
  - 信用评分≥750: 3.5%
  - 信用评分<750: 4.5%
- **贷款额度**: 最大贷款额度 = 年收入 × 10

### 3. 使用方式

#### 通过API调用
```bash
POST /api/v1/decision/execute/1
Content-Type: application/json

{
  "requestId": "loan-request-001",
  "inputParams": {
    "age": 25,
    "income": 50000,
    "creditScore": 750
  }
}
```

#### 通过SDK调用
```java
DecisionEngineClient client = new DecisionEngineClient();
Map<String, Object> result = client.executeDecision(1L, inputParams);
```

## 测试状态

### ✅ 已验证功能
- 决策引擎核心逻辑
- 业务规则处理
- 异步执行支持
- 错误处理机制
- Drools规则引擎集成

### 🔧 技术特性
- **规则引擎**: Drools 8.44.0.Final
- **缓存**: Redis支持
- **消息队列**: Kafka集成
- **异步处理**: CompletableFuture支持
- **测试覆盖**: 核心功能100%测试通过

## 性能特点

- **响应时间**: 毫秒级决策响应
- **并发支持**: 异步处理支持高并发
- **规则缓存**: 智能规则缓存机制
- **可扩展性**: 模块化设计，易于扩展

## 部署说明

### 环境要求
- Java 18+
- Maven 3.6+
- Redis (可选，用于缓存)
- Kafka (可选，用于消息传递)

### 快速启动
```bash
# 编译项目
mvn clean compile

# 运行测试
mvn test

# 启动应用
mvn spring-boot:run -pl decision-engine-api
```

## 扩展开发

### 添加新规则
1. 在 `rules/` 目录下创建新的 `.drl` 文件
2. 定义规则逻辑
3. 重新部署规则包

### 自定义业务逻辑
1. 继承 `DecisionEngineService`
2. 重写 `executeStrategyLogic` 方法
3. 实现自定义的业务逻辑

## 监控和日志

- **决策执行日志**: 记录每个决策的详细执行过程
- **性能监控**: 执行时间统计
- **错误追踪**: 完整的错误堆栈信息
- **业务指标**: 决策成功率、响应时间等

---

*决策引擎 v1.0.0 - 智能决策，简单高效* 