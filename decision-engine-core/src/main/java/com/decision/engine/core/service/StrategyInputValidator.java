package com.decision.engine.core.service;

import com.decision.engine.core.domain.InputValues;
import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.ValueCopier;
import com.decision.engine.core.domain.exception.InputValidationException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Validates and normalises request inputs against the input contract of a strategy release.
 *
 * <p>Declared variables are type-checked and normalised; undeclared inputs are passed through
 * unchanged (forward compatibility for rules that read extra facts).</p>
 */
public class StrategyInputValidator {

    private final int maxInputEntries;

    public StrategyInputValidator(int maxInputEntries) {
        if (maxInputEntries < 1) {
            throw new IllegalArgumentException("maxInputEntries must be >= 1");
        }
        this.maxInputEntries = maxInputEntries;
    }

    public Map<String, Object> prepare(List<InputVariable> variables, Map<String, Object> rawInput) {
        List<ValidationProblem> problems = new ArrayList<>();
        if (rawInput == null) {
            throw new InputValidationException(List.of(
                    new ValidationProblem("inputParams", "must not be null")));
        }
        if (rawInput.size() > maxInputEntries) {
            problems.add(new ValidationProblem("inputParams",
                    "must not contain more than " + maxInputEntries + " entries"));
        }

        Map<String, Object> prepared = new LinkedHashMap<>(ValueCopier.mutableDeepCopy(rawInput));
        if (variables != null) {
            for (InputVariable variable : variables) {
                if (variable == null || variable.code() == null) {
                    continue;
                }
                String code = variable.code();
                Object value = rawInput.get(code);
                boolean supplied = value != null;
                if (!supplied) {
                    if (variable.defaultValue() != null) {
                        value = variable.defaultValue();
                        supplied = true;
                    } else if (Boolean.TRUE.equals(variable.required())) {
                        problems.add(new ValidationProblem("inputParams." + code, "is required"));
                        continue;
                    } else {
                        continue;
                    }
                }
                try {
                    prepared.put(code, InputValues.normalize(variable.type(), value));
                } catch (IllegalArgumentException e) {
                    problems.add(new ValidationProblem(
                            "inputParams." + code,
                            supplied && rawInput.get(code) == null
                                    ? "default value is invalid: " + e.getMessage()
                                    : e.getMessage()));
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new InputValidationException(problems);
        }
        return prepared;
    }
}
