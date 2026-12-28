package com.decision.engine.core.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable result of a decision execution (or the current state of an asynchronous one).
 */
public record DecisionOutcome(
        String requestId,
        Long projectId,
        String environment,
        String strategyReleaseId,
        String strategyVersion,
        DecisionStatus status,
        Map<String, Object> result,
        ErrorCode errorCode,
        String errorMessage,
        int firedRules,
        Instant startedAt,
        Instant completedAt,
        long durationMs) {

    public DecisionOutcome {
        result = result == null
                ? null
                : Collections.unmodifiableMap(new LinkedHashMap<>(result));
    }

    public static DecisionOutcome success(DecisionCommand command,
                                          StrategyRelease release,
                                          Map<String, Object> result,
                                          int firedRules,
                                          Instant startedAt,
                                          Instant completedAt) {
        return new DecisionOutcome(
                command.requestId(),
                command.projectId(),
                command.environment(),
                release.releaseId(),
                release.version(),
                DecisionStatus.SUCCESS,
                result,
                null,
                null,
                firedRules,
                startedAt,
                completedAt,
                duration(startedAt, completedAt));
    }

    public static DecisionOutcome failure(DecisionCommand command,
                                          StrategyRelease release,
                                          ErrorCode errorCode,
                                          String errorMessage,
                                          int firedRules,
                                          Instant startedAt,
                                          Instant completedAt) {
        return new DecisionOutcome(
                command.requestId(),
                command.projectId(),
                command.environment(),
                release.releaseId(),
                release.version(),
                DecisionStatus.FAILED,
                null,
                errorCode,
                errorMessage,
                firedRules,
                startedAt,
                completedAt,
                duration(startedAt, completedAt));
    }

    public static DecisionOutcome processing(DecisionCommand command,
                                             StrategyRelease release,
                                             Instant startedAt) {
        return new DecisionOutcome(
                command.requestId(),
                command.projectId(),
                command.environment(),
                release.releaseId(),
                release.version(),
                DecisionStatus.PROCESSING,
                null,
                null,
                null,
                0,
                startedAt,
                null,
                0L);
    }

    private static long duration(Instant startedAt, Instant completedAt) {
        if (startedAt == null || completedAt == null) {
            return 0L;
        }
        return Math.max(0L, completedAt.toEpochMilli() - startedAt.toEpochMilli());
    }
}
