package com.decision.engine.core.infrastructure.memory;

import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.port.DecisionOutcomeStore;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-process outcome store for tests and single-node development. Production uses the Redis
 * implementation so that result lookup and idempotency work across replicas.
 */
public class InMemoryDecisionOutcomeStore implements DecisionOutcomeStore {

    private final ConcurrentMap<String, Entry> store = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryDecisionOutcomeStore() {
        this(Clock.systemUTC());
    }

    public InMemoryDecisionOutcomeStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void save(DecisionOutcome outcome, Duration ttl) {
        store.put(outcome.requestId(), new Entry(outcome, clock.millis() + ttl.toMillis()));
    }

    @Override
    public Optional<DecisionOutcome> find(String requestId) {
        Entry entry = store.get(requestId);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.expiresAtMillis <= clock.millis()) {
            store.remove(requestId, entry);
            return Optional.empty();
        }
        return Optional.of(entry.outcome);
    }

    @Override
    public void delete(String requestId) {
        store.remove(requestId);
    }

    private record Entry(DecisionOutcome outcome, long expiresAtMillis) {
    }
}
