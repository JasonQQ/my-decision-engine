package com.decision.engine.core.infrastructure.memory;

import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.port.StrategyRegistry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-process registry for tests and single-node development.
 */
public class InMemoryStrategyRegistry implements StrategyRegistry {

    private final Map<String, StrategyRelease> releases = new HashMap<>();
    private final Map<Long, Map<String, String>> versionIndex = new HashMap<>();
    private final Map<String, StrategyDeployment> activeDeployments = new HashMap<>();
    private final Map<String, List<StrategyDeployment>> deploymentHistory = new LinkedHashMap<>();

    @Override
    public synchronized void addRelease(StrategyRelease release) {
        Map<String, String> versions = versionIndex.computeIfAbsent(release.projectId(), ignored -> new HashMap<>());
        if (versions.containsKey(release.version()) || releases.containsKey(release.releaseId())) {
            throw new DuplicateStrategyVersionException(release.projectId(), release.version());
        }
        versions.put(release.version(), release.releaseId());
        releases.put(release.releaseId(), release);
    }

    @Override
    public synchronized Optional<StrategyRelease> findRelease(String releaseId) {
        return Optional.ofNullable(releases.get(releaseId));
    }

    @Override
    public synchronized Optional<StrategyRelease> findByVersion(Long projectId, String version) {
        Map<String, String> versions = versionIndex.get(projectId);
        if (versions == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(versions.get(version)).map(releases::get);
    }

    @Override
    public synchronized List<StrategyRelease> listReleases(Long projectId) {
        List<StrategyRelease> result = new ArrayList<>();
        for (StrategyRelease release : releases.values()) {
            if (release.projectId().equals(projectId)) {
                result.add(release);
            }
        }
        result.sort(Comparator.comparing(StrategyRelease::createdAt).reversed());
        return result;
    }

    @Override
    public synchronized StrategyDeployment activate(StrategyDeployment deployment) {
        StrategyRelease release = releases.get(deployment.releaseId());
        if (release == null || !release.projectId().equals(deployment.projectId())) {
            throw new StrategyReleaseNotFoundException(deployment.releaseId());
        }
        String key = key(deployment.projectId(), deployment.environment());
        activeDeployments.put(key, deployment);
        deploymentHistory.computeIfAbsent(key, ignored -> new ArrayList<>()).add(deployment);
        return deployment;
    }

    @Override
    public synchronized Optional<StrategyDeployment> activeDeployment(Long projectId, String environment) {
        return Optional.ofNullable(activeDeployments.get(key(projectId, environment)));
    }

    @Override
    public synchronized List<StrategyDeployment> deploymentHistory(Long projectId, String environment) {
        List<StrategyDeployment> history = deploymentHistory.get(key(projectId, environment));
        return history == null ? List.of() : List.copyOf(history);
    }

    private String key(Long projectId, String environment) {
        return projectId + ":" + environment;
    }
}
