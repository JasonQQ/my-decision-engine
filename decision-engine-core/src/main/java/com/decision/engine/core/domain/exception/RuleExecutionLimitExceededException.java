package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;

public class RuleExecutionLimitExceededException extends DecisionEngineException {

    private final String ruleCode;

    public RuleExecutionLimitExceededException(String ruleCode, int maxFirings) {
        super(ErrorCode.RULE_LIMIT_EXCEEDED,
                "rule '" + ruleCode + "' exceeded the maximum of " + maxFirings + " firings");
        this.ruleCode = ruleCode;
    }

    public String getRuleCode() {
        return ruleCode;
    }
}
