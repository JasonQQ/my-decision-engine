package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class InvalidDecisionRequestException extends DecisionEngineException {
    public InvalidDecisionRequestException(String message) {
        super(ErrorCode.INVALID_REQUEST, message);
    }
}
