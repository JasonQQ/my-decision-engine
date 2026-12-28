package com.decision.engine.core.port;

import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;

import java.util.List;
import java.util.Optional;

/**
 * Authoritative store for immutable strategy releases and environment deployments.
 *
 * <p>Implementations must enforce the {@code (projectId, version)} uniqueness constraint and
 * must make {@link #activate(StrategyDeployment)} update the active pointer and deployment
 * history consistently.</p>
 */
public interface StrategyRegistry {

    void addRelease(StrategyRelease release) throws DuplicateStrategyVersionException;

    Optional<StrategyRelease> findRelease(String releaseId);

    Optional<StrategyRelease> findByVersion(Long projectId, String version);

    /** Releases of a project, newest first. */
    List<StrategyRelease> listReleases(Long projectId);

    /**
     * Appends a deployment record and points the environment at its release.
     *
     * @throws StrategyReleaseNotFoundException when the release does not exist or belongs to
     *                                          another project
     */
    StrategyDeployment activate(StrategyDeployment deployment);

    Optional<StrategyDeployment> activeDeployment(Long projectId, String environment);

    /** Deployment history for an environment, oldest first. */
    List<StrategyDeployment> deploymentHistory(Long projectId, String environment);
}
