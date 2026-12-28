package com.decision.engine.api.dto;

import com.decision.engine.core.domain.ValidationProblem;

import java.util.List;

/**
 * Dry-run validation result of a strategy draft.
 */
public record ValidationResultResponse(boolean valid, List<ValidationProblem> problems) {
    public ValidationResultResponse {
        problems = problems == null ? List.of() : List.copyOf(problems);
    }
}
