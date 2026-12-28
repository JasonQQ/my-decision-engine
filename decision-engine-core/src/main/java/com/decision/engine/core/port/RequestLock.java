package com.decision.engine.core.port;

import java.time.Duration;
import java.util.Optional;

/**
 * Short-lived distributed lock used to serialise concurrent requests with the same requestId.
 */
public interface RequestLock {

    Optional<Handle> tryAcquire(String key, Duration lease);

    interface Handle {
        /** Releases the lock only if this handle still owns it. */
        void release();
    }
}
