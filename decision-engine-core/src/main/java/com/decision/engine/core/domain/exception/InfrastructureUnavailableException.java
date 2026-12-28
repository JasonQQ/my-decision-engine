package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class InfrastructureUnavailableException extends DecisionEngineException {
    public InfrastructureUnavailableException(String message, Throwable cause) {
        super(ErrorCode.INFRASTRUCTURE_UNAVAILABLE, message, cause);
    }
}
