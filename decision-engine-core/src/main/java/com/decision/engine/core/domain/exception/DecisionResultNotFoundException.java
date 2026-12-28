package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class DecisionResultNotFoundException extends DecisionEngineException {
    public DecisionResultNotFoundException(String requestId) {
        super(ErrorCode.DECISION_RESULT_NOT_FOUND,
                "decision result not found or expired: " + requestId);
    }
}
