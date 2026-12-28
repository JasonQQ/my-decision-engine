package com.decision.engine.core.port;

import com.decision.engine.core.domain.DecisionOutcome;

/**
 * Publishes completed decision outcomes to downstream consumers. Implementations must never
 * throw: event publication is best-effort and must not change the decision result.
 */
public interface DecisionEventPublisher {

    void publish(DecisionOutcome outcome);
}
