package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class IdempotencyConflictException extends DecisionEngineException {
    public IdempotencyConflictException(String requestId) {
        super(ErrorCode.IDEMPOTENCY_CONFLICT,
                "requestId was already used for a different project or environment: " + requestId);
    }
}
