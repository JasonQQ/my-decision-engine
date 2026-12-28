package com.decision.engine.core.port;

import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.domain.exception.RuleExecutionException;
import com.decision.engine.core.domain.exception.RuleExecutionLimitExceededException;

import java.util.Map;

/**
 * Port for an executable rule engine. The application layer only knows immutable rule
 * definitions and never touches Drools types.
 */
public interface RuleEngine {

    /**
     * Compiles (or returns a cached compilation of) a rule.
     *
     * @throws RuleCompilationException when the rule source is invalid
     */
    CompiledRule compile(StrategyRule rule);

    /**
     * Executes a compiled rule against a defensive copy of the given facts.
     *
     * @param maxFirings hard upper bound of rule firings; execution fails when it is reached
     * @throws RuleExecutionException             when a consequence fails
     * @throws RuleExecutionLimitExceededException when {@code maxFirings} is exhausted
     */
    RuleExecutionResult execute(CompiledRule compiledRule, Map<String, Object> facts, int maxFirings);

    /** Number of compiled rules currently cached. */
    int cacheSize();

    /** Evicts all cached compilations. Primarily for operations tooling and tests. */
    void clearCache();
}
