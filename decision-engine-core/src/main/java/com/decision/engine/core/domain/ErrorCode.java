package com.decision.engine.core.domain;

/**
 * Stable machine readable error codes. They are part of the public API contract and must never
 * be renamed without a version bump.
 */
public enum ErrorCode {
    INVALID_REQUEST,
    INPUT_VALIDATION_FAILED,
    STRATEGY_NOT_FOUND,
    STRATEGY_RELEASE_NOT_FOUND,
    STRATEGY_VALIDATION_FAILED,
    STRATEGY_VERSION_EXISTS,
    NO_ROLLBACK_TARGET,
    DECISION_IN_PROGRESS,
    IDEMPOTENCY_CONFLICT,
    DECISION_RESULT_NOT_FOUND,
    RULE_COMPILATION_FAILED,
    RULE_EXECUTION_FAILED,
    RULE_LIMIT_EXCEEDED,
    ASYNC_CAPACITY_EXCEEDED,
    INFRASTRUCTURE_UNAVAILABLE,
    INTERNAL_ERROR
}
