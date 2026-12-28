package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class DecisionInProgressException extends DecisionEngineException {
    public DecisionInProgressException(String requestId) {
        super(ErrorCode.DECISION_IN_PROGRESS,
                "decision request is already being processed: " + requestId);
    }
}
