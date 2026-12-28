package com.decision.engine.core.service;

import com.decision.engine.core.domain.Checksums;
import com.decision.engine.core.domain.EnvironmentNames;
import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.NoRollbackTargetException;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.domain.exception.StrategyValidationException;
import com.decision.engine.core.port.StrategyRegistry;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Strategy engineering lifecycle: validated release creation, environment activation and
 * rollback. Releases are immutable; every environment mutation appends an auditable
 * {@link StrategyDeployment}.
 */
public class StrategyManagementService {

    private final StrategyRegistry registry;
    private final StrategyValidator validator;
    private final Clock clock;

    public StrategyManagementService(StrategyRegistry registry, StrategyValidator validator, Clock clock) {
        this.registry = registry;
        this.validator = validator;
        this.clock = clock;
    }

    /** Validates a draft without persisting anything (dry-run for authoring tools). */
    public List<ValidationProblem> validate(StrategyDraft draft) {
        return validator.validate(draft);
    }

    /**
     * Validates, compiles and stores a new immutable release. The release becomes executable
     * once an environment is activated on it.
     */
    public StrategyRelease createRelease(StrategyDraft draft) {
        List<ValidationProblem> problems = validator.validate(draft);
        if (!problems.isEmpty()) {
            throw new StrategyValidationException(problems);
        }
        String releaseId = UUID.randomUUID().toString();
        String checksum = checksum(draft);
        StrategyRelease release = StrategyRelease.from(draft, releaseId, checksum, clock.instant());
        registry.addRelease(release);
        return release;
    }

    public StrategyDeployment activate(Long projectId, String environment, String releaseId, String actor) {
        requireProject(projectId);
        String normalisedEnvironment = EnvironmentNames.normalize(environment);
        String normalisedActor = requireActor(actor);
        StrategyRelease release = registry.findRelease(releaseId)
                .filter(candidate -> Objects.equals(candidate.projectId(), projectId))
                .orElseThrow(() -> new StrategyReleaseNotFoundException(releaseId));
        StrategyDeployment deployment = new StrategyDeployment(
                UUID.randomUUID().toString(),
                projectId,
                normalisedEnvironment,
                release.releaseId(),
                release.version(),
                normalisedActor,
                clock.instant());
        return registry.activate(deployment);
    }

    /**
     * Appends a deployment pointing at the most recent previously deployed release of the
     * environment. Rollback is itself an auditable deployment; history is never rewritten.
     */
    public StrategyDeployment rollback(Long projectId, String environment, String actor) {
        requireProject(projectId);
        String normalisedEnvironment = EnvironmentNames.normalize(environment);
        String normalisedActor = requireActor(actor);
        StrategyDeployment active = registry.activeDeployment(projectId, normalisedEnvironment)
                .orElseThrow(() -> new NoRollbackTargetException(projectId, normalisedEnvironment));
        List<StrategyDeployment> history = registry.deploymentHistory(projectId, normalisedEnvironment);
        String targetReleaseId = null;
        for (int i = history.size() - 1; i >= 0; i--) {
            StrategyDeployment entry = history.get(i);
            if (!Objects.equals(entry.releaseId(), active.releaseId())) {
                targetReleaseId = entry.releaseId();
                break;
            }
        }
        if (targetReleaseId == null) {
            throw new NoRollbackTargetException(projectId, normalisedEnvironment);
        }
        final String previousReleaseId = targetReleaseId;
        StrategyRelease release = registry.findRelease(previousReleaseId)
                .orElseThrow(() -> new StrategyReleaseNotFoundException(previousReleaseId));
        StrategyDeployment deployment = new StrategyDeployment(
                UUID.randomUUID().toString(),
                projectId,
                normalisedEnvironment,
                release.releaseId(),
                release.version(),
                normalisedActor,
                clock.instant());
        return registry.activate(deployment);
    }

    public Optional<StrategyDeployment> activeDeployment(Long projectId, String environment) {
        return registry.activeDeployment(projectId, EnvironmentNames.normalize(environment));
    }

    public List<StrategyDeployment> deploymentHistory(Long projectId, String environment) {
        return registry.deploymentHistory(projectId, EnvironmentNames.normalize(environment));
    }

    public Optional<StrategyRelease> findRelease(String releaseId) {
        return registry.findRelease(releaseId);
    }

    public List<StrategyRelease> listReleases(Long projectId) {
        requireProject(projectId);
        List<StrategyRelease> releases = registry.listReleases(projectId);
        return releases.stream()
                .sorted(Comparator.comparing(StrategyRelease::createdAt).reversed())
                .toList();
    }

    /**
     * Resolves the release currently active for a project/environment.
     */
    public StrategyRelease activeRelease(Long projectId, String environment) {
        String normalisedEnvironment = EnvironmentNames.normalize(environment);
        StrategyDeployment deployment = registry.activeDeployment(projectId, normalisedEnvironment)
                .orElseThrow(() -> new StrategyNotFoundException(projectId, normalisedEnvironment));
        return registry.findRelease(deployment.releaseId())
                .orElseThrow(() -> new StrategyNotFoundException(projectId, normalisedEnvironment));
    }

    private String checksum(StrategyDraft draft) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("project=").append(draft.projectId())
                .append("\nversion=").append(draft.version());
        draft.rules().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(StrategyRule::code, Comparator.nullsFirst(String::compareTo)))
                .forEach(rule -> canonical.append("\nrule=")
                        .append(rule.code()).append('\u0001')
                        .append(rule.name()).append('\u0001')
                        .append(rule.type()).append('\u0001')
                        .append(rule.priority()).append('\u0001')
                        .append(rule.enabled()).append('\u0001')
                        .append(rule.content()));
        draft.inputVariables().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(InputVariable::code, Comparator.nullsFirst(String::compareTo)))
                .forEach(variable -> canonical.append("\ninput=")
                        .append(variable.code()).append('\u0001')
                        .append(variable.type()).append('\u0001')
                        .append(variable.required()).append('\u0001')
                        .append(variable.defaultValue()).append('\u0001')
                        .append(variable.description()));
        return "sha256:" + Checksums.sha256Hex(canonical.toString());
    }

    private void requireProject(Long projectId) {
        if (projectId == null || projectId <= 0) {
            throw new StrategyValidationException(List.of(
                    new ValidationProblem("projectId", "must be a positive number")));
        }
    }

    private String requireActor(String actor) {
        if (actor == null || actor.isBlank()) {
            throw new StrategyValidationException(List.of(
                    new ValidationProblem("actor", "must not be blank")));
        }
        if (actor.length() > 100) {
            throw new StrategyValidationException(List.of(
                    new ValidationProblem("actor", "must be at most 100 characters")));
        }
        return actor.trim();
    }
}
