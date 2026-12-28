package com.decision.engine.core.domain;

/**
 * A single, field-addressable validation issue returned by strategy and input validation.
 */
public record ValidationProblem(String field, String message) {
    public ValidationProblem {
        field = field == null ? "request" : field;
        message = message == null ? "invalid value" : message;
    }
}
