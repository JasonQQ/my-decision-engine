package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class StrategyReleaseNotFoundException extends DecisionEngineException {
    public StrategyReleaseNotFoundException(String releaseId) {
        super(ErrorCode.STRATEGY_RELEASE_NOT_FOUND, "strategy release not found: " + releaseId);
    }
}
