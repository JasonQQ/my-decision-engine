package com.decision.engine.core.service;

import com.decision.engine.core.config.DecisionEngineProperties;
import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.RequestIdentifiers;
import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.exception.DecisionEngineException;
import com.decision.engine.core.domain.exception.DecisionInProgressException;
import com.decision.engine.core.domain.exception.IdempotencyConflictException;
import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.domain.exception.RuleExecutionException;
import com.decision.engine.core.domain.exception.RuleExecutionLimitExceededException;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.port.DecisionAsyncExecutor;
import com.decision.engine.core.port.DecisionEventPublisher;
import com.decision.engine.core.port.DecisionOutcomeStore;
import com.decision.engine.core.port.RequestLock;
import com.decision.engine.core.port.StrategyRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Application service orchestrating a decision request.
 *
 * <p>Flow: idempotent replay check → distributed per-request lock → resolve active release →
 * validate/normalise inputs → execute rules in a bounded engine → persist outcome → publish an
 * event (best effort).</p>
 *
 * <p>Key production properties:</p>
 * <ul>
 *   <li>The caller supplied {@code requestId} is the idempotency key. A terminal outcome is
 *       returned as-is on retry; a concurrent duplicate fails with
 *       {@code DECISION_IN_PROGRESS} (HTTP 409).</li>
 *   <li>The release resolved at submission time is pinned for the whole execution, so an
 *       activation happening concurrently cannot change the rules midway.</li>
 *   <li>Rule failures are captured as {@code FAILED} outcomes (with a sanitised message) so
 *       they are stored, queryable and auditable instead of only thrown.</li>
 *   <li>Redis availability is required for the authoritative outcome/idempotency store; Kafka
 *       publication is best-effort and never changes the decision.</li>
 * </ul>
 */
public class DecisionEngineService {

    private static final Logger log = LoggerFactory.getLogger(DecisionEngineService.class);

    private final StrategyRegistry strategyRegistry;
    private final StrategyExecutor strategyExecutor;
    private final StrategyInputValidator inputValidator;
    private final DecisionOutcomeStore outcomeStore;
    private final RequestLock requestLock;
    private final DecisionEventPublisher eventPublisher;
    private final DecisionAsyncExecutor asyncExecutor;
    private final DecisionEngineMetrics metrics;
    private final DecisionEngineProperties properties;
    private final Clock clock;

    public DecisionEngineService(StrategyRegistry strategyRegistry,
                                 StrategyExecutor strategyExecutor,
                                 StrategyInputValidator inputValidator,
                                 DecisionOutcomeStore outcomeStore,
                                 RequestLock requestLock,
                                 DecisionEventPublisher eventPublisher,
                                 DecisionAsyncExecutor asyncExecutor,
                                 DecisionEngineMetrics metrics,
                                 DecisionEngineProperties properties,
                                 Clock clock) {
        this.strategyRegistry = strategyRegistry;
        this.strategyExecutor = strategyExecutor;
        this.inputValidator = inputValidator;
        this.outcomeStore = outcomeStore;
        this.requestLock = requestLock;
        this.eventPublisher = eventPublisher;
        this.asyncExecutor = asyncExecutor;
        this.metrics = metrics;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Executes a decision synchronously.
     *
     * @throws DecisionEngineException for request errors (unknown strategy, invalid input,
     *                                 idempotency conflict, lock contention, storage outage)
     */
    public DecisionOutcome execute(DecisionCommand command) {
        requireCommand(command);
        String previousRequestId = MDC.get("requestId");
        MDC.put("requestId", command.requestId());
        try {
            return executeInternal(command);
        } finally {
            restoreMdc(previousRequestId);
        }
    }

    private DecisionOutcome executeInternal(DecisionCommand command) {
        DecisionOutcome replay = terminalReplay(command);
        if (replay != null) {
            metrics.recordIdempotentReplay();
            return replay;
        }
        RequestLock.Handle lock = acquireLock(command);
        try {
            replay = terminalReplay(command);
            if (replay != null) {
                metrics.recordIdempotentReplay();
                return replay;
            }
            PreparedDecision prepared = prepare(command);
            DecisionOutcome outcome = run(prepared);
            persistAndPublish(outcome);
            return outcome;
        } finally {
            lock.release();
        }
    }

    /**
     * Submits a decision for asynchronous execution.
     *
     * @return the stored {@code PROCESSING} outcome, or the terminal outcome when the
     *         requestId was already completed (idempotent replay)
     * @throws DecisionEngineException when the strategy/inputs are invalid, the request is
     *                                 already running, or the executor has no capacity
     */
    public DecisionOutcome submitAsync(DecisionCommand command) {
        requireCommand(command);
        String previousRequestId = MDC.get("requestId");
        MDC.put("requestId", command.requestId());
        try {
            return submitAsyncInternal(command);
        } finally {
            restoreMdc(previousRequestId);
        }
    }

    private DecisionOutcome submitAsyncInternal(DecisionCommand command) {
        DecisionOutcome replay = terminalReplay(command);
        if (replay != null) {
            metrics.recordIdempotentReplay();
            return replay;
        }
        RequestLock.Handle lock = acquireLock(command);
        boolean handedOff = false;
        try {
            replay = terminalReplay(command);
            if (replay != null) {
                metrics.recordIdempotentReplay();
                return replay;
            }
            PreparedDecision prepared = prepare(command);
            DecisionOutcome processing =
                    DecisionOutcome.processing(command, prepared.release(), prepared.startedAt());
            outcomeStore.save(processing, properties.getOutcomeTtl());
            try {
                asyncExecutor.execute(() -> runAsync(prepared, lock));
                handedOff = true;
            } catch (RuntimeException e) {
                try {
                    outcomeStore.delete(command.requestId());
                } catch (RuntimeException deleteFailure) {
                    log.warn("Could not remove PROCESSING outcome after async rejection, requestId={}",
                            command.requestId(), deleteFailure);
                }
                metrics.recordAsyncRejection();
                throw e;
            }
            return processing;
        } finally {
            if (!handedOff) {
                lock.release();
            }
        }
    }

    /**
     * Looks up a stored outcome (SUCCESS, FAILED or PROCESSING).
     */
    public Optional<DecisionOutcome> findOutcome(String requestId) {
        String validRequestId = RequestIdentifiers.requireValid(requestId);
        String previousRequestId = MDC.get("requestId");
        MDC.put("requestId", validRequestId);
        try {
            return outcomeStore.find(validRequestId);
        } finally {
            restoreMdc(previousRequestId);
        }
    }

    private void runAsync(PreparedDecision prepared, RequestLock.Handle lock) {
        String requestId = prepared.command().requestId();
        String previousRequestId = MDC.get("requestId");
        MDC.put("requestId", requestId);
        try {
            DecisionOutcome outcome = run(prepared);
            persistAndPublish(outcome);
        } catch (Exception e) {
            log.error("Async decision execution failed unexpectedly, requestId={}", requestId, e);
            try {
                DecisionOutcome failed = DecisionOutcome.failure(
                        prepared.command(), prepared.release(), ErrorCode.INTERNAL_ERROR,
                        "internal error", 0, prepared.startedAt(), clock.instant());
                outcomeStore.save(failed, properties.getOutcomeTtl());
                metrics.recordOutcome(failed);
                eventPublisher.publish(failed);
            } catch (Exception nested) {
                log.error("Could not persist failed async decision, requestId={}", requestId, nested);
            }
        } finally {
            lock.release();
            restoreMdc(previousRequestId);
        }
    }

    private DecisionOutcome run(PreparedDecision prepared) {
        StrategyRelease release = prepared.release();
        DecisionCommand command = prepared.command();
        Instant startedAt = prepared.startedAt();
        try {
            StrategyExecutionResult result = strategyExecutor.execute(release, prepared.input());
            return DecisionOutcome.success(
                    command, release, result.facts(), result.firedRules(),
                    startedAt, clock.instant());
        } catch (RuleExecutionLimitExceededException e) {
            log.warn("Decision exceeded rule firing limit, requestId={}, releaseId={}, ruleCode={}",
                    command.requestId(), release.releaseId(), e.getRuleCode());
            return DecisionOutcome.failure(command, release, e.getErrorCode(),
                    "rule execution limit exceeded", 0, startedAt, clock.instant());
        } catch (RuleCompilationException e) {
            log.error("Validated strategy failed to compile at execution time, requestId={}, releaseId={}",
                    command.requestId(), release.releaseId(), e);
            return DecisionOutcome.failure(command, release, e.getErrorCode(),
                    "strategy rule compilation failed", 0, startedAt, clock.instant());
        } catch (RuleExecutionException e) {
            log.warn("Rule execution failed, requestId={}, releaseId={}, ruleCode={}",
                    command.requestId(), release.releaseId(), e.getRuleCode(), e);
            return DecisionOutcome.failure(command, release, e.getErrorCode(),
                    "rule '" + e.getRuleCode() + "' execution failed",
                    0, startedAt, clock.instant());
        } catch (RuntimeException e) {
            log.error("Unexpected decision execution failure, requestId={}, releaseId={}",
                    command.requestId(), release.releaseId(), e);
            return DecisionOutcome.failure(command, release, ErrorCode.INTERNAL_ERROR,
                    "internal error", 0, startedAt, clock.instant());
        }
    }

    private PreparedDecision prepare(DecisionCommand command) {
        StrategyDeployment deployment = strategyRegistry
                .activeDeployment(command.projectId(), command.environment())
                .orElseThrow(() -> new StrategyNotFoundException(command.projectId(), command.environment()));
        StrategyRelease release = strategyRegistry.findRelease(deployment.releaseId())
                .orElseThrow(() -> new StrategyNotFoundException(command.projectId(), command.environment()));
        Map<String, Object> preparedInput =
                inputValidator.prepare(release.inputVariables(), command.inputParams());
        return new PreparedDecision(command, release, preparedInput, clock.instant());
    }

    private void persistAndPublish(DecisionOutcome outcome) {
        try {
            outcomeStore.save(outcome, properties.getOutcomeTtl());
        } finally {
            metrics.recordOutcome(outcome);
        }
        try {
            eventPublisher.publish(outcome);
        } catch (RuntimeException e) {
            // A publisher bug must not turn a successful decision into a failure.
            metrics.recordEventPublishFailure();
            log.warn("Decision event publication failed, requestId={}", outcome.requestId(), e);
        }
    }

    private DecisionOutcome terminalReplay(DecisionCommand command) {
        DecisionOutcome existing = outcomeStore.find(command.requestId()).orElse(null);
        if (existing == null) {
            return null;
        }
        if (!existing.projectId().equals(command.projectId())
                || !existing.environment().equals(command.environment())) {
            throw new IdempotencyConflictException(command.requestId());
        }
        return existing.status().isTerminal() ? existing : null;
    }

    private RequestLock.Handle acquireLock(DecisionCommand command) {
        return requestLock.tryAcquire(command.requestId(), properties.getRequestLockLease())
                .orElseThrow(() -> {
                    metrics.recordLockConflict();
                    return new DecisionInProgressException(command.requestId());
                });
    }

    private void requireCommand(DecisionCommand command) {
        if (command == null) {
            throw new InvalidDecisionRequestException("decision command must not be null");
        }
    }

    private void restoreMdc(String previousRequestId) {
        if (previousRequestId == null) {
            MDC.remove("requestId");
        } else {
            MDC.put("requestId", previousRequestId);
        }
    }

    private record PreparedDecision(
            DecisionCommand command,
            StrategyRelease release,
            Map<String, Object> input,
            Instant startedAt) {
    }
}
