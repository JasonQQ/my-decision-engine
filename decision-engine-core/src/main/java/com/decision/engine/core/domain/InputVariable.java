package com.decision.engine.core.domain;

/**
 * Input contract entry of a strategy release.
 *
 * @param code         key expected in {@code inputParams}
 * @param type         declared type, used to validate and normalise incoming values
 * @param required     whether a value (or a default) must be present
 * @param defaultValue optional JSON-compatible default value
 * @param description  human readable description
 */
public record InputVariable(
        String code,
        VariableType type,
        Boolean required,
        Object defaultValue,
        String description) {

    public InputVariable {
        required = required != null && required;
    }
}
