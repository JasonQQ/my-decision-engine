package com.decision.engine.core.service;

import com.decision.engine.core.config.DecisionEngineProperties;
import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.DecisionStatus;
import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.VariableType;
import com.decision.engine.core.domain.exception.AsyncCapacityExceededException;
import com.decision.engine.core.domain.exception.DecisionInProgressException;
import com.decision.engine.core.domain.exception.IdempotencyConflictException;
import com.decision.engine.core.domain.exception.InputValidationException;
import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.infrastructure.drools.DroolsRuleEngine;
import com.decision.engine.core.infrastructure.memory.InMemoryDecisionOutcomeStore;
import com.decision.engine.core.infrastructure.memory.InMemoryRequestLock;
import com.decision.engine.core.infrastructure.memory.InMemoryStrategyRegistry;
import com.decision.engine.core.port.CompiledRule;
import com.decision.engine.core.port.DecisionAsyncExecutor;
import com.decision.engine.core.port.DecisionEventPublisher;
import com.decision.engine.core.port.RequestLock;
import com.decision.engine.core.port.RuleEngine;
import com.decision.engine.core.port.RuleExecutionResult;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionEngineServiceTest {

    private DecisionEngineProperties properties;
    private CountingRuleEngine ruleEngine;
    private InMemoryStrategyRegistry strategyRegistry;
    private StrategyManagementService strategyManagement;
    private InMemoryDecisionOutcomeStore outcomeStore;
    private InMemoryRequestLock requestLock;
    private List<DecisionOutcome> publishedOutcomes;
    private QueueingAsyncExecutor asyncExecutor;
    private SimpleMeterRegistry meterRegistry;
    private StrategyInputValidator inputValidator;
    private DecisionEngineService service;

    @BeforeEach
    void setUp() {
        properties = new DecisionEngineProperties();
        ruleEngine = new CountingRuleEngine(
                new DroolsRuleEngine(50, Duration.ofMinutes(5)));
        strategyRegistry = new InMemoryStrategyRegistry();
        StrategyValidator validator = new StrategyValidator(ruleEngine, 200, 100_000, 500);
        strategyManagement = new StrategyManagementService(
                strategyRegistry, validator, Clock.systemUTC());
        outcomeStore = new InMemoryDecisionOutcomeStore();
        requestLock = new InMemoryRequestLock();
        publishedOutcomes = new CopyOnWriteArrayList<>();
        asyncExecutor = new QueueingAsyncExecutor();
        meterRegistry = new SimpleMeterRegistry();
        inputValidator = new StrategyInputValidator(200);
        service = newService(properties.getExecution().getMaxFirings());
    }

    private DecisionEngineService newService(int maxFirings) {
        DecisionEventPublisher publisher = publishedOutcomes::add;
        return new DecisionEngineService(
                strategyRegistry,
                new StrategyExecutor(ruleEngine, maxFirings),
                inputValidator,
                outcomeStore,
                requestLock,
                publisher,
                asyncExecutor,
                new DecisionEngineMetrics(meterRegistry),
                properties,
                Clock.systemUTC());
    }

    @Test
    void executesActiveReleaseStoresOutcomePublishesEventAndRecordsMetrics() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        DecisionCommand command = command("req-success", 1L, Map.of("amount", 100));

        DecisionOutcome outcome = service.execute(command);

        assertThat(outcome.status()).isEqualTo(DecisionStatus.SUCCESS);
        assertThat(outcome.result())
                .containsEntry("approved", true)
                .containsEntry("amount", 100);
        assertThat(outcome.firedRules()).isEqualTo(1);
        assertThat(outcome.strategyVersion()).isEqualTo("1.0.0");
        assertThat(outcome.strategyReleaseId()).isNotBlank();
        assertThat(outcome.durationMs()).isGreaterThanOrEqualTo(0);
        assertThat(outcomeStore.find("req-success")).contains(outcome);
        assertThat(publishedOutcomes).containsExactly(outcome);
        assertThat(ruleEngine.executeCalls).hasValue(1);
        assertThat(meterRegistry.get("decision.engine.decisions")
                .tags("status", "SUCCESS", "environment", "prod").counter().count()).isEqualTo(1.0);
    }

    @Test
    void replaysTerminalOutcomeForSameRequestIdWithoutReExecuting() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        DecisionCommand command = command("req-replay", 1L, Map.of("amount", 100));

        DecisionOutcome first = service.execute(command);
        DecisionOutcome replay = service.execute(command);

        assertThat(replay).isEqualTo(first);
        assertThat(ruleEngine.executeCalls).hasValue(1);
        assertThat(publishedOutcomes).hasSize(1);
        assertThat(meterRegistry.get("decision.engine.idempotent.replays").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void rejectsRequestIdReusedForDifferentProjectOrEnvironment() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        service.execute(command("req-conflict", 1L, Map.of()));

        assertThatThrownBy(() -> service.execute(command("req-conflict", 2L, Map.of())))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThatThrownBy(() -> service.execute(new DecisionCommand(
                "req-conflict", 1L, "test", Map.of(), null, null, null)))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void failsWhenNoStrategyIsActiveForProject() {
        DecisionCommand command = command("req-missing", 42L, Map.of());

        assertThatThrownBy(() -> service.execute(command))
                .isInstanceOf(StrategyNotFoundException.class);
        assertThat(outcomeStore.find("req-missing")).isEmpty();
    }

    @Test
    void validatesInputsAndReleasesLockAfterFailure() throws Exception {
        StrategyRule rule = new StrategyRule("adult", "adult", null, RuleType.RULE,
                "rule \"adult\" when $map : Map() then "
                        + "$map.put(\"adult\", ((Number) $map.get(\"age\")).intValue() >= 18); end",
                0, true);
        StrategyDraft draft = new StrategyDraft(1L, "1.0.0", "adult", null, List.of(rule),
                List.of(new InputVariable("age", VariableType.INTEGER, true, null, null)),
                "tester");
        StrategyRelease release = strategyManagement.createRelease(draft);
        strategyManagement.activate(1L, "prod", release.releaseId(), "tester");
        ruleEngine.reset();

        assertThatThrownBy(() -> service.execute(command("req-input", 1L, Map.of())))
                .isInstanceOf(InputValidationException.class);
        assertThat(outcomeStore.find("req-input")).isEmpty();
        RequestLock.Handle handle = requestLock
                .tryAcquire("req-input", Duration.ofMinutes(1))
                .orElseThrow(() -> new AssertionError("lock was not released"));
        handle.release();

        DecisionOutcome outcome = service.execute(command("req-input", 1L, Map.of("age", 21)));
        assertThat(outcome.status()).isEqualTo(DecisionStatus.SUCCESS);
        assertThat(outcome.result()).containsEntry("adult", true);
    }

    @Test
    void capturesRuleFailureAsStoredFailedOutcomeWithSanitisedMessage() {
        publishStrategy(1L, "1.0.0", new StrategyRule("explode", "explode", null,
                RuleType.RULE,
                "rule \"explode\" when $map : Map() then "
                        + "throw new RuntimeException(\"secret internal detail\"); end",
                0, true));

        DecisionOutcome outcome = service.execute(command("req-fail", 1L, Map.of()));

        assertThat(outcome.status()).isEqualTo(DecisionStatus.FAILED);
        assertThat(outcome.errorCode()).isEqualTo(ErrorCode.RULE_EXECUTION_FAILED);
        assertThat(outcome.errorMessage())
                .isEqualTo("rule 'explode' execution failed")
                .doesNotContain("secret internal detail");
        assertThat(outcome.result()).isNull();
        assertThat(outcomeStore.find("req-fail")).contains(outcome);
        assertThat(publishedOutcomes).containsExactly(outcome);
    }

    @Test
    void recordsFiringLimitExceededAsFailedOutcome() {
        publishStrategy(1L, "1.0.0", new StrategyRule("loop", "loop", null, RuleType.RULE,
                "rule \"loop\" when $map : Map() then insert(new HashMap()); end", 0, true));
        service = newService(5);

        DecisionOutcome outcome = service.execute(command("req-limit", 1L, Map.of()));

        assertThat(outcome.status()).isEqualTo(DecisionStatus.FAILED);
        assertThat(outcome.errorCode()).isEqualTo(ErrorCode.RULE_LIMIT_EXCEEDED);
    }

    @Test
    void rejectsConcurrentDuplicateWhileLockIsHeld() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        RequestLock.Handle handle = requestLock
                .tryAcquire("req-busy", Duration.ofMinutes(1))
                .orElseThrow();
        try {
            assertThatThrownBy(() -> service.execute(command("req-busy", 1L, Map.of())))
                    .isInstanceOf(DecisionInProgressException.class);
        } finally {
            handle.release();
        }
        assertThat(service.execute(command("req-busy", 1L, Map.of())).status())
                .isEqualTo(DecisionStatus.SUCCESS);
    }

    @Test
    void asyncSubmissionStoresProcessingOutcomeThenCompletesOnWorker() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        DecisionCommand command = command("req-async", 1L, Map.of("amount", 100));

        DecisionOutcome submitted = service.submitAsync(command);

        assertThat(submitted.status()).isEqualTo(DecisionStatus.PROCESSING);
        assertThat(submitted.strategyReleaseId()).isNotBlank();
        assertThat(outcomeStore.find("req-async")).isPresent().get()
                .extracting(DecisionOutcome::status).isEqualTo(DecisionStatus.PROCESSING);
        assertThat(asyncExecutor.tasks).hasSize(1);
        assertThat(publishedOutcomes).isEmpty();

        asyncExecutor.runAll();

        DecisionOutcome completed = outcomeStore.find("req-async").orElseThrow();
        assertThat(completed.status()).isEqualTo(DecisionStatus.SUCCESS);
        assertThat(completed.result()).containsEntry("approved", true);
        assertThat(publishedOutcomes).containsExactly(completed);
        assertThat(ruleEngine.executeCalls).hasValue(1);
        // Same requestId replayed synchronously returns the stored terminal outcome.
        assertThat(service.execute(command)).isEqualTo(completed);
        assertThat(ruleEngine.executeCalls).hasValue(1);
    }

    @Test
    void asyncSubmissionReplaysTerminalOutcomeWithoutScheduling() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        DecisionCommand command = command("req-async-replay", 1L, Map.of());
        DecisionOutcome completed = service.execute(command);

        DecisionOutcome replay = service.submitAsync(command);

        assertThat(replay).isEqualTo(completed);
        assertThat(asyncExecutor.tasks).isEmpty();
        assertThat(ruleEngine.executeCalls).hasValue(1);
    }

    @Test
    void asyncRejectionRemovesProcessingOutcomeAndReleasesLock() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        asyncExecutor.rejectWithCapacityError = true;
        DecisionCommand command = command("req-rejected", 1L, Map.of());

        assertThatThrownBy(() -> service.submitAsync(command))
                .isInstanceOf(AsyncCapacityExceededException.class);
        assertThat(outcomeStore.find("req-rejected")).isEmpty();
        RequestLock.Handle handle = requestLock
                .tryAcquire("req-rejected", Duration.ofMinutes(1))
                .orElseThrow(() -> new AssertionError("lock was not released"));
        handle.release();
        assertThat(meterRegistry.get("decision.engine.async.rejected").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void asyncWorkerStoresFailedOutcomeWhenRuleFails() {
        publishStrategy(1L, "1.0.0", new StrategyRule("explode", "explode", null,
                RuleType.RULE,
                "rule \"explode\" when $map : Map() then throw new RuntimeException(\"boom\"); end",
                0, true));

        service.submitAsync(command("req-async-fail", 1L, Map.of()));
        asyncExecutor.runAll();

        DecisionOutcome outcome = outcomeStore.find("req-async-fail").orElseThrow();
        assertThat(outcome.status()).isEqualTo(DecisionStatus.FAILED);
        assertThat(outcome.errorCode()).isEqualTo(ErrorCode.RULE_EXECUTION_FAILED);
        assertThat(publishedOutcomes).hasSize(1);
        // lock released: the same request id can be replayed
        assertThat(service.execute(command("req-async-fail", 1L, Map.of()))).isEqualTo(outcome);
    }

    @Test
    void findOutcomeValidatesRequestIdAndReturnsEmptyWhenMissing() {
        assertThat(service.findOutcome("does-not-exist")).isEmpty();
        assertThatThrownBy(() -> service.findOutcome("bad id with spaces"))
                .isInstanceOf(InvalidDecisionRequestException.class);
    }

    @Test
    void invalidRequestIdIsRejectedByCommand() {
        assertThatThrownBy(() -> new DecisionCommand("", 1L, "prod", Map.of(), null, null, null))
                .isInstanceOf(InvalidDecisionRequestException.class);
        assertThatThrownBy(() -> new DecisionCommand("bad id", 1L, "prod", Map.of(), null, null, null))
                .isInstanceOf(InvalidDecisionRequestException.class);
    }

    @Test
    void requestInputIsIsolatedFromRuleMutation() {
        publishStrategy(1L, "1.0.0", successRule("approve"));
        Map<String, Object> input = new HashMap<>();
        input.put("amount", 100);
        DecisionCommand command = command("req-isolated", 1L, input);

        service.execute(command);

        assertThat(command.inputParams()).doesNotContainKey("approved");
        assertThat(input).doesNotContainKey("approved");
    }

    private void publishStrategy(Long projectId, String version, StrategyRule... rules) {
        StrategyDraft draft = new StrategyDraft(
                projectId, version, "test", "test strategy",
                List.of(rules), List.of(), "tester");
        StrategyRelease release = strategyManagement.createRelease(draft);
        strategyManagement.activate(projectId, "prod", release.releaseId(), "tester");
        ruleEngine.reset();
    }

    private StrategyRule successRule(String name) {
        return new StrategyRule(name, name, null, RuleType.RULE,
                "rule \"" + name + "\" when $map : Map() then $map.put(\"approved\", true); end",
                0, true);
    }

    private DecisionCommand command(String requestId, Long projectId, Map<String, Object> input) {
        return new DecisionCommand(requestId, projectId, "prod", input, null, null, null);
    }

    private static final class CountingRuleEngine implements RuleEngine {
        private final RuleEngine delegate;
        private final AtomicInteger executeCalls = new AtomicInteger();

        private CountingRuleEngine(RuleEngine delegate) {
            this.delegate = delegate;
        }

        @Override
        public CompiledRule compile(StrategyRule rule) {
            return delegate.compile(rule);
        }

        @Override
        public RuleExecutionResult execute(CompiledRule compiledRule, Map<String, Object> facts,
                                           int maxFirings) {
            executeCalls.incrementAndGet();
            return delegate.execute(compiledRule, facts, maxFirings);
        }

        @Override
        public int cacheSize() {
            return delegate.cacheSize();
        }

        @Override
        public void clearCache() {
            delegate.clearCache();
        }

        private void reset() {
            executeCalls.set(0);
        }
    }

    private static final class QueueingAsyncExecutor implements DecisionAsyncExecutor {
        private final List<Runnable> tasks = new ArrayList<>();
        private boolean rejectWithCapacityError;

        @Override
        public void execute(Runnable task) {
            if (rejectWithCapacityError) {
                throw new AsyncCapacityExceededException("queue full", null);
            }
            tasks.add(task);
        }

        private void runAll() {
            while (!tasks.isEmpty()) {
                tasks.remove(0).run();
            }
        }
    }
}
