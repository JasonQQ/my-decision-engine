package com.decision.engine.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.actuate.metrics.AutoConfigureMetrics;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full-stack test over real HTTP with the in-memory infrastructure: strategy publishing,
 * activation, synchronous execution, idempotency, async execution, rollback and actuator
 * endpoints. No external Redis/Kafka is required.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "decision.engine.infrastructure=memory",
                "decision.engine.kafka.enabled=false",
                "management.health.redis.enabled=false",
                "logging.level.com.decision.engine=WARN"
        })
@AutoConfigureMetrics
class DecisionEngineApiIntegrationTest {

    private static final String LOAN_RULE = """
            rule "approve_loan"
            when
                $map : Map()
                eval(((Number) $map.get("age")).intValue() >= 18)
                eval(((Number) $map.get("income")).doubleValue() >= 30000)
            then
                $map.put("loanApproved", true);
                $map.put("interestRate", $map.get("income") instanceof Number
                        && ((Number) $map.get("income")).doubleValue() >= 60000 ? 3.5 : 4.5);
            end
            """;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void strategyLifecycleDecisionExecutionIdempotencyAndRollback() {
        long projectId = 1001L;
        Map<String, Object> releaseOne = createRelease(projectId, "1.0.0", LOAN_RULE);
        String releaseOneId = (String) releaseOne.get("releaseId");
        assertThat(releaseOne.get("checksum")).asString().startsWith("sha256:");

        ResponseEntity<Map> deployment = post(
                "/api/v1/strategies/" + projectId + "/deployments",
                Map.of("releaseId", releaseOneId, "environment", "prod", "actor", "integration-test"));
        assertThat(deployment.getStatusCode()).isEqualTo(HttpStatus.OK);

        String requestId = "it-" + UUID.randomUUID();
        Map<String, Object> decisionBody = new LinkedHashMap<>();
        decisionBody.put("requestId", requestId);
        decisionBody.put("environment", "prod");
        decisionBody.put("inputParams", Map.of("age", 25, "income", 50000));

        ResponseEntity<Map> first = post("/api/v1/decision/execute/" + projectId, decisionBody);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody()).containsEntry("requestId", requestId)
                .containsEntry("status", "SUCCESS")
                .containsEntry("strategyVersion", "1.0.0");
        assertThat(asMap(first.getBody().get("result")))
                .containsEntry("loanApproved", true)
                .containsEntry("interestRate", 4.5);
        assertThat(((Number) first.getBody().get("firedRules")).intValue()).isEqualTo(1);

        // Idempotent replay of the same requestId returns the stored outcome.
        ResponseEntity<Map> replay = post("/api/v1/decision/execute/" + projectId, decisionBody);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(replay.getBody().get("durationMs")).isEqualTo(first.getBody().get("durationMs"));

        // Result lookup
        ResponseEntity<Map> stored = restTemplate.getForEntity(
                "/api/v1/decision/result/" + requestId, Map.class);
        assertThat(stored.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(stored.getBody()).containsEntry("status", "SUCCESS");

        // Async execution
        String asyncRequestId = "it-async-" + UUID.randomUUID();
        Map<String, Object> asyncBody = new LinkedHashMap<>();
        asyncBody.put("requestId", asyncRequestId);
        asyncBody.put("inputParams", Map.of("age", 30, "income", 80000));
        ResponseEntity<Map> accepted =
                post("/api/v1/decision/execute-async/" + projectId, asyncBody);
        assertThat(accepted.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        Map<String, Object> asyncResult = awaitResult(asyncRequestId);
        assertThat(asyncResult).containsEntry("status", "SUCCESS");
        assertThat(asMap(asyncResult.get("result")))
                .containsEntry("loanApproved", true)
                .containsEntry("interestRate", 3.5);

        // Required input validation
        Map<String, Object> invalidBody = new LinkedHashMap<>();
        invalidBody.put("requestId", "it-invalid-" + UUID.randomUUID());
        invalidBody.put("inputParams", Map.of("income", 50000));
        ResponseEntity<Map> invalid =
                post("/api/v1/decision/execute/" + projectId, invalidBody);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody()).containsEntry("errorCode", "INPUT_VALIDATION_FAILED");

        // New version -> activate -> rollback to previous version
        Map<String, Object> releaseTwo = createRelease(projectId, "2.0.0", LOAN_RULE);
        String releaseTwoId = (String) releaseTwo.get("releaseId");
        post("/api/v1/strategies/" + projectId + "/deployments",
                Map.of("releaseId", releaseTwoId, "environment", "prod", "actor", "integration-test"));
        ResponseEntity<Map> rolledBack = post(
                "/api/v1/strategies/" + projectId + "/rollback?environment=prod&actor=integration-test",
                null);
        assertThat(rolledBack.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rolledBack.getBody()).containsEntry("releaseId", releaseOneId);

        Map<String, Object> afterRollback = Map.of(
                "requestId", "it-rollback-" + UUID.randomUUID(),
                "inputParams", Map.of("age", 25, "income", 50000));
        ResponseEntity<Map> rollbackDecision =
                post("/api/v1/decision/execute/" + projectId, afterRollback);
        assertThat(rollbackDecision.getBody()).containsEntry("strategyVersion", "1.0.0");

        ResponseEntity<Map> invalidEnvironment = restTemplate.getForEntity(
                "/api/v1/strategies/" + projectId + "/deployments/active?environment=bad!env",
                Map.class);
        assertThat(invalidEnvironment.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalidEnvironment.getBody()).containsEntry("errorCode", "INVALID_REQUEST");
    }

    @Test
    void actuatorAndOpenApiEndpointsAreAvailable() {
        ResponseEntity<Map> health = restTemplate.getForEntity("/actuator/health", Map.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).containsEntry("status", "UP");

        ResponseEntity<String> metrics =
                restTemplate.getForEntity("/actuator/prometheus", String.class);
        assertThat(metrics.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(metrics.getBody()).contains("jvm_memory_used_bytes");

        ResponseEntity<String> apiDocs = restTemplate.getForEntity("/v3/api-docs", String.class);
        assertThat(apiDocs.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(apiDocs.getBody()).contains("/api/v1/decision/execute/{projectId}");
    }

    private Map<String, Object> createRelease(long projectId, String version, String ruleContent) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("code", "loan_rules");
        rule.put("name", "Loan rules");
        rule.put("type", "RULE");
        rule.put("content", ruleContent);

        Map<String, Object> age = new LinkedHashMap<>();
        age.put("code", "age");
        age.put("type", "INTEGER");
        age.put("required", true);
        Map<String, Object> income = new LinkedHashMap<>();
        income.put("code", "income");
        income.put("type", "DECIMAL");
        income.put("required", true);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", version);
        body.put("name", "Loan approval");
        body.put("createdBy", "integration-test");
        body.put("rules", List.of(rule));
        body.put("inputVariables", List.of(age, income));

        ResponseEntity<Map> response =
                post("/api/v1/strategies/" + projectId + "/releases", body);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private Map<String, Object> awaitResult(String requestId) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            ResponseEntity<Map> response = restTemplate.getForEntity(
                    "/api/v1/decision/result/" + requestId, Map.class);
            if (response.getStatusCode() == HttpStatus.OK
                    && !"PROCESSING".equals(response.getBody().get("status"))) {
                return response.getBody();
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted while awaiting async decision", e);
            }
        }
        throw new AssertionError("async decision did not complete in time: " + requestId);
    }

    private ResponseEntity<Map> post(String path, Object body) {
        return restTemplate.postForEntity(path, body, Map.class);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }
}
