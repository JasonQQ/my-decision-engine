package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class StrategyNotFoundException extends DecisionEngineException {
    public StrategyNotFoundException(Long projectId, String environment) {
        super(ErrorCode.STRATEGY_NOT_FOUND,
                "no active strategy for project " + projectId + " in environment '" + environment + "'");
    }
}
