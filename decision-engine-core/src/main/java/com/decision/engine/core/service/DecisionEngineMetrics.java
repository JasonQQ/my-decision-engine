package com.decision.engine.core.service;

import com.decision.engine.core.domain.DecisionOutcome;
import io.micrometer.core.instrument.MeterRegistry;

import java.time.Duration;

/**
 * Micrometer metrics of the decision engine. Tags deliberately exclude requestId/projectId to
 * keep cardinality bounded.
 */
public class DecisionEngineMetrics {

    private final MeterRegistry registry;

    public DecisionEngineMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordOutcome(DecisionOutcome outcome) {
        if (outcome == null || !outcome.status().isTerminal()) {
            return;
        }
        String environment = outcome.environment() == null ? "unknown" : outcome.environment();
        registry.counter("decision.engine.decisions",
                "status", outcome.status().name(),
                "environment", environment).increment();
        registry.timer("decision.engine.decision.duration",
                "status", outcome.status().name(),
                "environment", environment)
                .record(Duration.ofMillis(Math.max(0L, outcome.durationMs())));
        if (outcome.errorCode() != null) {
            registry.counter("decision.engine.decision.failures",
                    "error_code", outcome.errorCode().name()).increment();
        }
    }

    public void recordIdempotentReplay() {
        registry.counter("decision.engine.idempotent.replays").increment();
    }

    public void recordLockConflict() {
        registry.counter("decision.engine.lock.conflicts").increment();
    }

    public void recordAsyncRejection() {
        registry.counter("decision.engine.async.rejected").increment();
    }

    public void recordEventPublishFailure() {
        registry.counter("decision.engine.events.publish.failures").increment();
    }

    public void recordValidationFailure(String kind) {
        registry.counter("decision.engine.validation.failures", "kind", kind).increment();
    }
}
