package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class DuplicateStrategyVersionException extends DecisionEngineException {
    public DuplicateStrategyVersionException(Long projectId, String version) {
        super(ErrorCode.STRATEGY_VERSION_EXISTS,
                "strategy project " + projectId + " already has version '" + version + "'");
    }
}
