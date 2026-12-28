package com.decision.engine.core.port;

import com.decision.engine.core.domain.DecisionOutcome;

import java.time.Duration;
import java.util.Optional;

/**
 * Stores decision outcomes for result lookup and idempotent replay.
 */
public interface DecisionOutcomeStore {

    void save(DecisionOutcome outcome, Duration ttl);

    Optional<DecisionOutcome> find(String requestId);

    void delete(String requestId);
}
