package com.decision.engine.core.domain;

/**
 * One executable rule inside a strategy release.
 *
 * <p>Rules of a strategy are executed in priority order (higher first, then rule code) and share
 * the same fact map. Higher priority therefore means "runs earlier and may enrich facts for the
 * next rule".</p>
 */
public record StrategyRule(
        String code,
        String name,
        String description,
        RuleType type,
        String content,
        Integer priority,
        Boolean enabled) {

    public StrategyRule {
        priority = priority == null ? 0 : priority;
        enabled = enabled == null || enabled;
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }
}
