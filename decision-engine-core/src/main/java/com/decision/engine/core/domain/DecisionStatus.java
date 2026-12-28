package com.decision.engine.core.domain;

/**
 * Lifecycle status of a decision.
 *
 * <p>{@code PROCESSING} is only ever persisted for asynchronous requests. Every synchronous
 * request ends in one of the terminal states so that callers never have to poll.</p>
 */
public enum DecisionStatus {
    PROCESSING,
    SUCCESS,
    FAILED;

    public boolean isTerminal() {
        return this != PROCESSING;
    }
}
