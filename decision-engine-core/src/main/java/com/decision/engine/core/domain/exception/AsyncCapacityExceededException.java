package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class AsyncCapacityExceededException extends DecisionEngineException {
    public AsyncCapacityExceededException(String message, Throwable cause) {
        super(ErrorCode.ASYNC_CAPACITY_EXCEEDED, message, cause);
    }
}
