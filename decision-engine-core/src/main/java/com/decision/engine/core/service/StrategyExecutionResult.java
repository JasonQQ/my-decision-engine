package com.decision.engine.core.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregated result of executing all enabled rules of a strategy.
 */
public record StrategyExecutionResult(
        Map<String, Object> facts,
        int firedRules,
        List<String> executedRuleCodes) {

    public StrategyExecutionResult {
        facts = facts == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        executedRuleCodes = executedRuleCodes == null ? List.of() : List.copyOf(executedRuleCodes);
    }
}
