package com.decision.engine.core.domain;

import java.time.Instant;

/**
 * Immutable audit record of an environment being pointed at a strategy release.
 */
public record StrategyDeployment(
        String deploymentId,
        Long projectId,
        String environment,
        String releaseId,
        String releaseVersion,
        String actor,
        Instant deployedAt) {
}
