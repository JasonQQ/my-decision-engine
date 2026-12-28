package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.ValidationProblem;

import java.util.List;

public class InputValidationException extends DecisionEngineException {
    public InputValidationException(List<ValidationProblem> problems) {
        super(ErrorCode.INPUT_VALIDATION_FAILED, "input validation failed", problems);
    }
}
