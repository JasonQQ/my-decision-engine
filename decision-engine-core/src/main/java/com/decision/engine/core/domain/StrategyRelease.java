package com.decision.engine.core.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable, versioned runtime artifact of a strategy project.
 *
 * <p>A release is never mutated. Publishing creates a new release, activation points an
 * environment at a release, and rollback appends a new deployment that points at an older
 * release. Keeping content immutable makes execution deterministic and auditable.</p>
 */
public record StrategyRelease(
        String releaseId,
        Long projectId,
        String version,
        String name,
        String description,
        List<StrategyRule> rules,
        List<InputVariable> inputVariables,
        String checksum,
        String createdBy,
        Instant createdAt) {

    public StrategyRelease {
        rules = rules == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(rules));
        inputVariables = inputVariables == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(inputVariables));
    }

    public static StrategyRelease from(StrategyDraft draft, String releaseId, String checksum, Instant createdAt) {
        return new StrategyRelease(
                releaseId,
                draft.projectId(),
                draft.version(),
                draft.name(),
                draft.description(),
                draft.rules(),
                draft.inputVariables(),
                checksum,
                draft.createdBy(),
                createdAt);
    }
}
