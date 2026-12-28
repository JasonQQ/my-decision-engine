package com.decision.engine.core.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Redis adapters persist domain records as JSON; this guards the (de)serialisation contract.
 */
class JsonRoundTripTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void strategyReleaseRoundTrips() throws Exception {
        StrategyRelease release = new StrategyRelease(
                "release-1", 1L, "1.0.0", "name", "desc",
                List.of(new StrategyRule("r1", "Rule 1", null, RuleType.RULE,
                        "rule \"r1\" when $map : Map() then $map.put(\"ok\", true); end",
                        10, true)),
                List.of(new InputVariable("age", VariableType.INTEGER, true, 18, "age")),
                "sha256:abc", "tester",
                Instant.parse("2026-01-01T00:00:00.123Z"));

        StrategyRelease restored = mapper.readValue(
                mapper.writeValueAsString(release), StrategyRelease.class);

        assertThat(restored).isEqualTo(release);
    }

    @Test
    void decisionOutcomeRoundTrips() throws Exception {
        StrategyRelease release = new StrategyRelease(
                "release-1", 1L, "1.0.0", "name", null,
                List.of(new StrategyRule("r1", "Rule 1", null, RuleType.RULE, "content", 0, true)),
                List.of(), "sha256:abc", "tester", Instant.parse("2026-01-01T00:00:00Z"));
        DecisionCommand command = new DecisionCommand(
                "req-1", 1L, "prod", Map.of("amount", 100), "user", "biz", "127.0.0.1");
        DecisionOutcome outcome = DecisionOutcome.success(
                command, release, Map.of("approved", true, "amount", 100), 2,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00.050Z"));

        DecisionOutcome restored = mapper.readValue(
                mapper.writeValueAsString(outcome), DecisionOutcome.class);

        assertThat(restored).isEqualTo(outcome);
        assertThat(restored.durationMs()).isEqualTo(50L);
    }

    @Test
    void failedOutcomeWithErrorCodeRoundTrips() throws Exception {
        StrategyRelease release = new StrategyRelease(
                "release-1", 1L, "1.0.0", "name", null,
                List.of(new StrategyRule("r1", "Rule 1", null, RuleType.RULE, "content", 0, true)),
                List.of(), "sha256:abc", "tester", Instant.parse("2026-01-01T00:00:00Z"));
        DecisionCommand command = new DecisionCommand(
                "req-1", 1L, "prod", Map.of(), null, null, null);
        DecisionOutcome outcome = DecisionOutcome.failure(
                command, release, ErrorCode.RULE_EXECUTION_FAILED, "rule 'r1' execution failed",
                0, Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00.010Z"));

        DecisionOutcome restored = mapper.readValue(
                mapper.writeValueAsString(outcome), DecisionOutcome.class);

        assertThat(restored).isEqualTo(outcome);
        assertThat(restored.errorCode()).isEqualTo(ErrorCode.RULE_EXECUTION_FAILED);
    }
}
