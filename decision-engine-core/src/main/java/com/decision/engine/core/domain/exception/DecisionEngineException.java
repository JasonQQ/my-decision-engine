package com.decision.engine.core.domain.exception;

import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.ValidationProblem;

import java.util.List;

/**
 * Base exception for all domain failures. Carries a stable {@link ErrorCode} so that transport
 * layers can map failures without parsing messages.
 */
public class DecisionEngineException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ValidationProblem> problems;

    public DecisionEngineException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of(), null);
    }

    public DecisionEngineException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, List.of(), cause);
    }

    public DecisionEngineException(ErrorCode errorCode, String message,
                                   List<ValidationProblem> problems) {
        this(errorCode, message, problems, null);
    }

    public DecisionEngineException(ErrorCode errorCode, String message,
                                   List<ValidationProblem> problems, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.problems = problems == null ? List.of() : List.copyOf(problems);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<ValidationProblem> getProblems() {
        return problems;
    }
}
