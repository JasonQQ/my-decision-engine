package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.ValidationProblem;

import java.util.List;

public class RuleCompilationException extends DecisionEngineException {
    public RuleCompilationException(List<ValidationProblem> problems) {
        super(ErrorCode.RULE_COMPILATION_FAILED, "rule compilation failed", problems);
    }

    public RuleCompilationException(String message) {
        super(ErrorCode.RULE_COMPILATION_FAILED, message);
    }
}
