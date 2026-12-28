# 决策引擎使用示例

> 完整接口、错误码与配置见 [README](../README.md) 与 [架构设计](../docs/ARCHITECTURE.md)。

## 1. 发布一个贷款审批策略

规则通过 `Map` fact 读写数据。输入契约声明了 `age: INTEGER`、`income: DECIMAL`，
因此执行时 `income` 会被归一化为 `Double`，`age` 为 `Integer`。

```bash
curl -s -X POST http://localhost:8080/api/v1/strategies/1/releases \
  -H 'Content-Type: application/json' -d '{
  "version": "1.0.0",
  "name": "Loan approval",
  "createdBy": "alice",
  "inputVariables": [
    {"code": "age", "type": "INTEGER", "required": true},
    {"code": "income", "type": "DECIMAL", "required": true}
  ],
  "rules": [{
    "code": "loan_rules",
    "name": "Loan approval rules",
    "type": "RULE",
    "content": "rule \"approve_loan\"\nwhen\n    $map : Map()\n    eval(((Number) $map.get(\"age\")).intValue() >= 18)\n    eval(((Number) $map.get(\"income\")).doubleValue() >= 30000)\nthen\n    $map.put(\"loanApproved\", true);\n    $map.put(\"interestRate\", ((Number) $map.get(\"income\")).doubleValue() >= 60000 ? 3.5 : 4.5);\nend"
  }]
}'
```

返回 `201` 与不可变版本对象（含 `releaseId`、`sha256` 校验和）。发布时会做结构校验与 DRL 编译校验，
校验失败返回 `400 STRATEGY_VALIDATION_FAILED` 与字段级 `errors`。

激活到 `prod`：

```bash
curl -s -X POST http://localhost:8080/api/v1/strategies/1/deployments \
  -H 'Content-Type: application/json' \
  -d '{"releaseId":"<releaseId>","environment":"prod","actor":"alice"}'
```

## 2. 同步执行（`requestId` 幂等）

```bash
curl -s -X POST http://localhost:8080/api/v1/decision/execute/1 \
  -H 'Content-Type: application/json' -d '{
  "requestId": "loan-request-001",
  "inputParams": {"age": 25, "income": 50000}
}'
```

```json
{
  "requestId": "loan-request-001",
  "projectId": 1,
  "environment": "prod",
  "status": "SUCCESS",
  "result": {"age": 25, "income": 50000.0, "loanApproved": true, "interestRate": 4.5},
  "firedRules": 1,
  "durationMs": 2,
  "strategyVersion": "1.0.0"
}
```

同一个 `requestId` 再次提交会直接返回已存储结果，不会重新执行规则。

## 3. 异步执行

```bash
curl -s -X POST http://localhost:8080/api/v1/decision/execute-async/1 \
  -H 'Content-Type: application/json' \
  -d '{"requestId":"loan-request-002","inputParams":{"age":30,"income":80000}}'
# 202 {"requestId":"loan-request-002","status":"PROCESSING", ...}

curl -s http://localhost:8080/api/v1/decision/result/loan-request-002
# 200；status 为 PROCESSING / SUCCESS / FAILED
```

## 4. 版本升级与回滚

```bash
# 发布 2.0.0 并激活
curl -s -X POST http://localhost:8080/api/v1/strategies/1/deployments \
  -H 'Content-Type: application/json' \
  -d '{"releaseId":"<releaseId-2.0.0>","environment":"prod","actor":"alice"}'

# 回滚到上一个不同版本（追加一条部署记录，不改写历史）
curl -s -X POST 'http://localhost:8080/api/v1/strategies/1/rollback?environment=prod&actor=ops'
```

## 5. Java SDK

```java
SdkConfig config = SdkConfig.builder()
    .apiUrl("http://localhost:8080")
    .connectTimeout(2000)
    .readTimeout(5000)
    .maxRetries(2)          // 仅重试连接失败 / 429 / 5xx，同一 requestId 幂等
    .retryInterval(200)
    .defaultEnvironment("prod")
    .build();

try (DecisionEngineSdk sdk = new DecisionEngineSdk(config)) {
    Map<String, Object> result = sdk.executeDecision(1L, Map.of("age", 25, "income", 50000));
    System.out.println(result);

    String requestId = sdk.executeDecisionAsync(1L, Map.of("age", 30, "income", 80000));
    DecisionResult decision = sdk.awaitDecisionResult(requestId, Duration.ofSeconds(10));
    if (decision.isSuccess()) {
        System.out.println(decision.result());
    } else {
        System.err.println(decision.errorCode() + ": " + decision.errorMessage());
    }
}
```
