package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class RuleExecutionException extends DecisionEngineException {

    private final String ruleCode;

    public RuleExecutionException(String ruleCode, String message, Throwable cause) {
        super(ErrorCode.RULE_EXECUTION_FAILED, message, cause);
        this.ruleCode = ruleCode;
    }

    public String getRuleCode() {
        return ruleCode;
    }
}
