package com.decision.engine.core.port;

import com.decision.engine.core.domain.exception.AsyncCapacityExceededException;

/**
 * Bounded executor for asynchronous decision jobs.
 */
public interface DecisionAsyncExecutor {

    /**
     * @throws AsyncCapacityExceededException when no queue capacity is available
     */
    void execute(Runnable task);
}
