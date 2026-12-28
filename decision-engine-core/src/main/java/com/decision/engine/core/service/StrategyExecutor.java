package com.decision.engine.core.service;

import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValueCopier;
import com.decision.engine.core.domain.exception.RuleExecutionLimitExceededException;
import com.decision.engine.core.port.CompiledRule;
import com.decision.engine.core.port.RuleEngine;
import com.decision.engine.core.port.RuleExecutionResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Executes the enabled rules of a release in priority order (higher priority first, then rule
 * code) against one shared fact map. The firing budget is global for the whole strategy, so a
 * chain of rules cannot multiply into unbounded work.
 */
public class StrategyExecutor {

    private final RuleEngine ruleEngine;
    private final int maxFirings;

    public StrategyExecutor(RuleEngine ruleEngine, int maxFirings) {
        if (maxFirings < 1) {
            throw new IllegalArgumentException("maxFirings must be >= 1");
        }
        this.ruleEngine = ruleEngine;
        this.maxFirings = maxFirings;
    }

    public StrategyExecutionResult execute(StrategyRelease release, Map<String, Object> inputFacts) {
        List<StrategyRule> ordered = release.rules().stream()
                .filter(StrategyRule::isEnabled)
                .sorted(Comparator
                        .comparingInt((StrategyRule rule) -> rule.priority() == null ? 0 : rule.priority())
                        .reversed()
                        .thenComparing(StrategyRule::code))
                .toList();

        Map<String, Object> facts = ValueCopier.mutableDeepCopy(inputFacts);
        int totalFired = 0;
        List<String> executed = new ArrayList<>(ordered.size());
        for (StrategyRule rule : ordered) {
            int remaining = maxFirings - totalFired;
            if (remaining <= 0) {
                throw new RuleExecutionLimitExceededException(rule.code(), maxFirings);
            }
            CompiledRule compiled = ruleEngine.compile(rule);
            RuleExecutionResult result = ruleEngine.execute(compiled, facts, remaining);
            facts = result.facts();
            totalFired += result.firedRules();
            executed.add(rule.code());
        }
        return new StrategyExecutionResult(facts, totalFired, executed);
    }
}
