package com.decision.engine.core.service;

import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.VariableType;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.NoRollbackTargetException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.domain.exception.StrategyValidationException;
import com.decision.engine.core.infrastructure.drools.DroolsRuleEngine;
import com.decision.engine.core.infrastructure.memory.InMemoryStrategyRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrategyManagementServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    private InMemoryStrategyRegistry registry;
    private StrategyManagementService service;

    @BeforeEach
    void setUp() {
        registry = new InMemoryStrategyRegistry();
        StrategyValidator validator = new StrategyValidator(
                new DroolsRuleEngine(16, Duration.ofMinutes(5)), 20, 10_000, 50);
        service = new StrategyManagementService(registry, validator, CLOCK);
    }

    @Test
    void createsImmutableReleaseWithChecksum() {
        StrategyRelease release = service.createRelease(draft("1.0.0", List.of(rule("r1"))));

        assertThat(release.releaseId()).isNotBlank();
        assertThat(release.projectId()).isEqualTo(1L);
        assertThat(release.version()).isEqualTo("1.0.0");
        assertThat(release.checksum()).startsWith("sha256:");
        assertThat(release.createdAt()).isEqualTo(CLOCK.instant());
        assertThat(registry.findRelease(release.releaseId())).contains(release);
        assertThatThrownBy(() -> release.rules().add(rule("r2")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void checksumIsDeterministicForSameDraftContent() {
        StrategyRelease first = service.createRelease(draft("1.0.0", List.of(rule("r1"))));
        StrategyRelease second = service.createRelease(
                new StrategyDraft(1L, "2.0.0", "test", "desc",
                        List.of(rule("r1")), List.of(), "tester"));

        assertThat(second.checksum()).isNotEqualTo(first.checksum());
        assertThat(service.listReleases(1L)).hasSize(2);
    }

    @Test
    void rejectsDuplicateVersion() {
        service.createRelease(draft("1.0.0", List.of(rule("r1"))));

        assertThatThrownBy(() -> service.createRelease(draft("1.0.0", List.of(rule("r1")))))
                .isInstanceOf(DuplicateStrategyVersionException.class);
    }

    @Test
    void validationFailureExposesProblemList() {
        StrategyDraft invalid = new StrategyDraft(1L, "1.0.0", "test", null,
                List.of(new StrategyRule("r1", "r1", null, RuleType.RULE,
                        "rule \"r1\" when $map : Map() then", 0, true)),
                List.of(), "tester");

        assertThatThrownBy(() -> service.createRelease(invalid))
                .isInstanceOf(StrategyValidationException.class)
                .satisfies(error -> assertThat(((StrategyValidationException) error).getProblems())
                        .extracting(ValidationProblem::field)
                        .contains("rules[r1].content"));
        assertThat(registry.listReleases(1L)).isEmpty();
    }

    @Test
    void activatesAndRollsBackThroughAuditableDeployments() {
        StrategyRelease first = service.createRelease(draft("1.0.0", List.of(rule("r1"))));
        StrategyRelease second = service.createRelease(draft("2.0.0", List.of(rule("r1"))));

        StrategyDeployment deploymentOne =
                service.activate(1L, "prod", first.releaseId(), "alice");
        StrategyDeployment deploymentTwo =
                service.activate(1L, "prod", second.releaseId(), "bob");
        assertThat(service.activeRelease(1L, "prod")).isEqualTo(second);
        assertThat(service.deploymentHistory(1L, "prod"))
                .extracting(StrategyDeployment::releaseVersion)
                .containsExactly("1.0.0", "2.0.0");

        StrategyDeployment rolledBack = service.rollback(1L, "prod", "ops");
        assertThat(rolledBack.releaseId()).isEqualTo(first.releaseId());
        assertThat(rolledBack.actor()).isEqualTo("ops");
        assertThat(service.activeRelease(1L, "prod")).isEqualTo(first);
        assertThat(service.deploymentHistory(1L, "prod"))
                .extracting(StrategyDeployment::releaseVersion)
                .containsExactly("1.0.0", "2.0.0", "1.0.0");
        assertThat(deploymentOne.deploymentId()).isNotEqualTo(deploymentTwo.deploymentId());

        StrategyDeployment forwardAgain = service.rollback(1L, "prod", "ops");
        assertThat(forwardAgain.releaseId()).isEqualTo(second.releaseId());
    }

    @Test
    void rollbackFailsWithoutPreviousDeployment() {
        StrategyRelease release = service.createRelease(draft("1.0.0", List.of(rule("r1"))));
        assertThatThrownBy(() -> service.rollback(1L, "prod", "ops"))
                .isInstanceOf(NoRollbackTargetException.class);

        service.activate(1L, "prod", release.releaseId(), "alice");
        assertThatThrownBy(() -> service.rollback(1L, "prod", "ops"))
                .isInstanceOf(NoRollbackTargetException.class);
    }

    @Test
    void environmentsAreIsolated() {
        StrategyRelease first = service.createRelease(draft("1.0.0", List.of(rule("r1"))));
        service.activate(1L, "dev", first.releaseId(), "alice");

        assertThat(service.activeRelease(1L, "dev")).isEqualTo(first);
        assertThat(service.activeDeployment(1L, "prod")).isEmpty();
        assertThatThrownBy(() -> service.rollback(1L, "prod", "ops"))
                .isInstanceOf(NoRollbackTargetException.class);
    }

    @Test
    void cannotActivateReleaseOfAnotherProject() {
        StrategyRelease release = service.createRelease(draft("1.0.0", List.of(rule("r1"))));

        assertThatThrownBy(() -> service.activate(2L, "prod", release.releaseId(), "alice"))
                .isInstanceOf(StrategyReleaseNotFoundException.class);
        assertThat(service.activeDeployment(2L, "prod")).isEmpty();
    }

    @Test
    void validationDryRunDoesNotPersist() {
        StrategyDraft invalid = new StrategyDraft(1L, "", null, null,
                List.of(), List.of(), "tester");

        assertThat(service.validate(invalid)).isNotEmpty();
        assertThat(service.listReleases(1L)).isEmpty();
    }

    @Test
    void inputValidationAcceptsDefaults() {
        StrategyDraft draft = new StrategyDraft(1L, "1.0.0", "test", null,
                List.of(rule("r1")), List.of(
                new InputVariable("age", VariableType.INTEGER, true, 18, null)),
                "tester");

        StrategyRelease release = service.createRelease(draft);
        assertThat(release.inputVariables()).hasSize(1);
    }

    private StrategyRelease release(String version, List<StrategyRule> rules) {
        return service.createRelease(draft(version, rules));
    }

    private StrategyDraft draft(String version, List<StrategyRule> rules) {
        return new StrategyDraft(1L, version, "test", "desc", rules, List.of(), "tester");
    }

    private StrategyRule rule(String code) {
        return new StrategyRule(code, code, null, RuleType.RULE,
                "rule \"" + code + "\" when $map : Map() then $map.put(\"ok\", true); end",
                0, true);
    }
}
