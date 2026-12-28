package com.decision.engine.core.domain;

import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;

import java.util.Map;

/**
 * Fully validated, immutable decision request.
 *
 * <p>The caller supplied {@code requestId} is the idempotency key: retrying the same request
 * returns the stored outcome instead of executing the strategy twice.</p>
 */
public record DecisionCommand(
        String requestId,
        Long projectId,
        String environment,
        Map<String, Object> inputParams,
        String userId,
        String businessId,
        String clientIp) {

    public DecisionCommand {
        requestId = RequestIdentifiers.requireValid(requestId);
        if (projectId == null || projectId <= 0) {
            throw new InvalidDecisionRequestException("projectId must be a positive number");
        }
        environment = EnvironmentNames.normalize(environment);
        if (inputParams == null) {
            throw new InvalidDecisionRequestException("inputParams must not be null");
        }
        inputParams = ValueCopier.immutableDeepCopy(inputParams);
    }

    public static DecisionCommand of(String requestId, Long projectId, Map<String, Object> inputParams) {
        return new DecisionCommand(requestId, projectId, EnvironmentNames.DEFAULT, inputParams, null, null, null);
    }
}
