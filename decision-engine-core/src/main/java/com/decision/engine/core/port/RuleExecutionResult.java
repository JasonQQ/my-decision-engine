package com.decision.engine.core.port;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Facts (and rule firing count) produced by one rule execution.
 */
public record RuleExecutionResult(Map<String, Object> facts, int firedRules) {

    public RuleExecutionResult {
        facts = facts == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        if (firedRules < 0) {
            throw new IllegalArgumentException("firedRules must not be negative");
        }
    }
}
