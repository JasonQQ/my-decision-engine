package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.ValidationProblem;

import java.util.List;

public class StrategyValidationException extends DecisionEngineException {
    public StrategyValidationException(List<ValidationProblem> problems) {
        super(ErrorCode.STRATEGY_VALIDATION_FAILED, "strategy validation failed", problems);
    }
}
