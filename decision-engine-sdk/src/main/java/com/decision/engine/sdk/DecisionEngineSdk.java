package com.decision.engine.sdk;

import com.decision.engine.sdk.client.DecisionEngineClient;
import com.decision.engine.sdk.config.SdkConfig;
import com.decision.engine.sdk.exception.DecisionEngineSdkException;
import com.decision.engine.sdk.model.DecisionResult;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Decision Engine SDK entry point.
 *
 * <p>Thread-safe and reusable: create one instance per application and close it on shutdown.
 * Every call accepts an explicit requestId overload so callers can make retries idempotent
 * across process restarts.</p>
 */
public class DecisionEngineSdk implements AutoCloseable {

    private final DecisionEngineClient client;

    public DecisionEngineSdk(SdkConfig config) {
        this.client = new DecisionEngineClient(config);
    }

    /** Executes a decision with an auto-generated requestId. */
    public Map<String, Object> executeDecision(Long projectId, Map<String, Object> inputParams) {
        return executeDecision(projectId, generateRequestId(), inputParams);
    }

    /** Executes a decision with a caller supplied idempotency key. */
    public Map<String, Object> executeDecision(Long projectId, String requestId,
                                               Map<String, Object> inputParams) {
        return client.executeDecision(projectId, requestId, inputParams);
    }

    /** Submits an asynchronous decision with an auto-generated requestId. */
    public String executeDecisionAsync(Long projectId, Map<String, Object> inputParams) {
        String requestId = generateRequestId();
        client.executeDecisionAsync(projectId, requestId, inputParams);
        return requestId;
    }

    /** Submits an asynchronous decision with a caller supplied idempotency key. */
    public String submitAsync(Long projectId, String requestId, Map<String, Object> inputParams) {
        client.executeDecisionAsync(projectId, requestId, inputParams);
        return requestId;
    }

    /**
     * Fetches the current state of a decision; {@code null} when not found or expired.
     */
    public DecisionResult getDecisionResult(String requestId) {
        return client.getDecisionResult(requestId);
    }

    /**
     * Polls until the decision reaches a terminal state (SUCCESS or FAILED).
     *
     * @throws DecisionEngineSdkException when the timeout is reached
     */
    public DecisionResult awaitDecisionResult(String requestId, Duration timeout) {
        return awaitDecisionResult(requestId, timeout, Duration.ofMillis(200));
    }

    public DecisionResult awaitDecisionResult(String requestId, Duration timeout,
                                              Duration pollInterval) {
        if (timeout == null || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must not be negative");
        }
        if (pollInterval == null || pollInterval.isZero() || pollInterval.isNegative()) {
            throw new IllegalArgumentException("pollInterval must be positive");
        }
        long deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            DecisionResult result = getDecisionResult(requestId);
            if (result != null && result.isTerminal()) {
                return result;
            }
            if (System.nanoTime() >= deadline) {
                throw new DecisionEngineSdkException(
                        "timed out waiting for decision result: " + requestId);
            }
            try {
                Thread.sleep(Math.min(pollInterval.toMillis(),
                        Math.max(1L, Duration.ofNanos(deadline - System.nanoTime()).toMillis())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DecisionEngineSdkException("interrupted while waiting for decision result", e);
            }
        }
    }

    @Override
    public void close() {
        // java.net.http.HttpClient in Java 17 has no close(); nothing to release.
    }

    private String generateRequestId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
