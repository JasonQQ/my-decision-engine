package com.decision.engine.core.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Authoring input used to create a new immutable strategy release.
 */
public record StrategyDraft(
        Long projectId,
        String version,
        String name,
        String description,
        List<StrategyRule> rules,
        List<InputVariable> inputVariables,
        String createdBy) {

    public StrategyDraft {
        rules = rules == null ? null : Collections.unmodifiableList(new ArrayList<>(rules));
        inputVariables = inputVariables == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(inputVariables));
    }
}
