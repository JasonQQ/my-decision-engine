package com.decision.engine.core.port;

/**
 * Opaque, thread-safe compiled rule produced by a {@link RuleEngine}.
 */
public interface CompiledRule {

    /** SHA-256 fingerprint of the normalised rule source. */
    String fingerprint();

    String ruleCode();
}
