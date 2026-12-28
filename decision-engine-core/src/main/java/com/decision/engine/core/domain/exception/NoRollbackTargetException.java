package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class NoRollbackTargetException extends DecisionEngineException {
    public NoRollbackTargetException(Long projectId, String environment) {
        super(ErrorCode.NO_ROLLBACK_TARGET,
                "no previous strategy release to roll back to for project " + projectId
                        + " in environment '" + environment + "'");
    }
}
