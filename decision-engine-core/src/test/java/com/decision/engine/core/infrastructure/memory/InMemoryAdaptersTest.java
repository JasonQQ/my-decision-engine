package com.decision.engine.core.infrastructure.memory;

import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.port.RequestLock;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryAdaptersTest {

    @Test
    void outcomeStoreHonoursTtl() {
        MutableClock clock = new MutableClock();
        InMemoryDecisionOutcomeStore store = new InMemoryDecisionOutcomeStore(clock);
        DecisionOutcome outcome = outcome();

        store.save(outcome, Duration.ofSeconds(60));
        assertThat(store.find("req-1")).contains(outcome);

        clock.advance(Duration.ofSeconds(61));
        assertThat(store.find("req-1")).isEmpty();
    }

    @Test
    void requestLockExpiresAndOldHandleCannotReleaseNewHolder() {
        MutableClock clock = new MutableClock();
        InMemoryRequestLock lock = new InMemoryRequestLock(clock);

        Optional<RequestLock.Handle> first = lock.tryAcquire("req-1", Duration.ofSeconds(30));
        assertThat(first).isPresent();
        assertThat(lock.tryAcquire("req-1", Duration.ofSeconds(30))).isEmpty();

        clock.advance(Duration.ofSeconds(31));
        Optional<RequestLock.Handle> second = lock.tryAcquire("req-1", Duration.ofSeconds(30));
        assertThat(second).isPresent();

        first.orElseThrow().release();
        assertThat(lock.tryAcquire("req-1", Duration.ofSeconds(30))).isEmpty();

        second.orElseThrow().release();
        assertThat(lock.tryAcquire("req-1", Duration.ofSeconds(30))).isPresent();
    }

    private DecisionOutcome outcome() {
        StrategyRelease release = new StrategyRelease(
                "r1", 1L, "1.0.0", "name", null,
                List.of(new StrategyRule("rule", "rule", null, RuleType.RULE, "content", 0, true)),
                List.of(), "sha256:abc", "tester", Instant.parse("2026-01-01T00:00:00Z"));
        DecisionCommand command = new DecisionCommand(
                "req-1", 1L, "prod", Map.of(), null, null, null);
        return DecisionOutcome.success(command, release, Map.of("ok", true), 1,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00.005Z"));
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now =
                new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }

        private void advance(Duration duration) {
            now.updateAndGet(current -> current.plus(duration));
        }
    }
}
