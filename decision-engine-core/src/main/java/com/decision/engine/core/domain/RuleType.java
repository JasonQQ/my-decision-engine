package com.decision.engine.core.domain;

/**
 * Executable rule types. Only Drools DRL rules are supported by the current runtime; the enum
 * exists so that new executors can be added without changing the release contract.
 */
public enum RuleType {
    RULE
}
