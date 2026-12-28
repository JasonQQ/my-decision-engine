package com.decision.engine.sdk.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Typed view of the response of {@code GET /api/v1/decision/result/{requestId}}.
 */
public record DecisionResult(
        String requestId,
        Long projectId,
        String environment,
        String status,
        Map<String, Object> result,
        String errorCode,
        String errorMessage,
        List<Map<String, Object>> errors,
        Integer firedRules,
        Long durationMs,
        String strategyReleaseId,
        String strategyVersion) {

    public DecisionResult {
        result = result == null
                ? null
                : Collections.unmodifiableMap(new LinkedHashMap<>(result));
        errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public boolean isSuccess() {
        return "SUCCESS".equals(status);
    }

    public boolean isTerminal() {
        return !"PROCESSING".equals(status);
    }
}
