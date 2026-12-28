package com.decision.engine.core.infrastructure.memory;

import com.decision.engine.core.port.RequestLock;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process request lock. Only correct within one JVM; production uses the Redis lock.
 */
public class InMemoryRequestLock implements RequestLock {

    private final ConcurrentHashMap<String, Token> locks = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRequestLock() {
        this(Clock.systemUTC());
    }

    public InMemoryRequestLock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Optional<Handle> tryAcquire(String key, Duration lease) {
        long now = clock.millis();
        String token = UUID.randomUUID().toString();
        Token candidate = new Token(token, now + lease.toMillis());
        Token current = locks.compute(key, (ignored, existing) ->
                existing == null || existing.expiresAtMillis <= now ? candidate : existing);
        if (current == candidate) {
            return Optional.of(() -> locks.computeIfPresent(key,
                    (ignored, existing) -> existing.token.equals(token) ? null : existing));
        }
        return Optional.empty();
    }

    private record Token(String token, long expiresAtMillis) {
    }
}
