package com.decision.engine.core.infrastructure.async;

import com.decision.engine.core.config.DecisionEngineProperties;
import com.decision.engine.core.domain.exception.AsyncCapacityExceededException;
import com.decision.engine.core.port.DecisionAsyncExecutor;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded thread pool for asynchronous decisions.
 *
 * <p>Uses {@link ThreadPoolExecutor.AbortPolicy} (surfaced as
 * {@code ASYNC_CAPACITY_EXCEEDED}, HTTP 429) instead of unbounded queues or caller-runs: a
 * saturated engine fails fast and protrudes back-pressure to the caller.</p>
 */
public class ThreadPoolDecisionAsyncExecutor implements DecisionAsyncExecutor, AutoCloseable {

    private final ThreadPoolExecutor executor;
    private final Duration awaitTermination;

    public ThreadPoolDecisionAsyncExecutor(DecisionEngineProperties.Async properties) {
        int core = Math.max(1, properties.getCorePoolSize());
        int max = Math.max(core, properties.getMaxPoolSize());
        BlockingQueue<Runnable> queue = properties.getQueueCapacity() > 0
                ? new ArrayBlockingQueue<>(properties.getQueueCapacity())
                : new SynchronousQueue<>();
        this.executor = new ThreadPoolExecutor(
                core,
                max,
                60L,
                TimeUnit.SECONDS,
                queue,
                new NamedThreadFactory("decision-async-"),
                new ThreadPoolExecutor.AbortPolicy());
        this.executor.allowCoreThreadTimeOut(true);
        this.awaitTermination = Duration.ofSeconds(Math.max(0, properties.getAwaitTerminationSeconds()));
    }

    @Override
    public void execute(Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            throw new AsyncCapacityExceededException(
                    "decision engine async queue is full", e);
        }
    }

    public int queueSize() {
        return executor.getQueue().size();
    }

    public int activeCount() {
        return executor.getActiveCount();
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(awaitTermination.toMillis(), TimeUnit.MILLISECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final AtomicInteger counter = new AtomicInteger(1);
        private final String prefix;

        private NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, prefix + counter.getAndIncrement());
            thread.setDaemon(false);
            return thread;
        }
    }
}
