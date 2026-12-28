package com.decision.engine.core.infrastructure.drools;

import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.domain.exception.RuleExecutionException;
import com.decision.engine.core.domain.exception.RuleExecutionLimitExceededException;
import com.decision.engine.core.port.CompiledRule;
import com.decision.engine.core.port.RuleExecutionResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DroolsRuleEngineTest {

    private final DroolsRuleEngine engine = new DroolsRuleEngine(16, Duration.ofMinutes(5));

    @AfterEach
    void clearCache() {
        engine.clearCache();
    }

    @Test
    void executesRuleAgainstDefensiveCopyOfFacts() {
        StrategyRule rule = rule("adult_rule", """
                rule "adult"
                when
                    $map : Map()
                    eval($map.get("age") != null && ((Number) $map.get("age")).intValue() >= 18)
                then
                    $map.put("adult", true);
                end
                """);
        Map<String, Object> input = new HashMap<>();
        input.put("age", 25);

        RuleExecutionResult result = engine.execute(engine.compile(rule), input, 100);

        assertThat(result.facts()).containsEntry("adult", true).containsEntry("age", 25);
        assertThat(result.firedRules()).isEqualTo(1);
        assertThat(input).doesNotContainKey("adult");
    }

    @Test
    void distinctRulesProduceDistinctCompiledModules() {
        CompiledRule addA = engine.compile(rule("add_a", """
                rule "add_a" when $map : Map() then $map.put("which", "a"); end
                """));
        CompiledRule addB = engine.compile(rule("add_b", """
                rule "add_b" when $map : Map() then $map.put("which", "b"); end
                """));

        assertThat(engine.execute(addA, Map.of(), 10).facts()).containsEntry("which", "a");
        assertThat(engine.execute(addB, Map.of(), 10).facts()).containsEntry("which", "b");
        assertThat(engine.cacheSize()).isEqualTo(2);
    }

    @Test
    void compiledRuleIsReusedForIdenticalContent() {
        String content = "rule \"same\" when $map : Map() then $map.put(\"hit\", true); end";
        CompiledRule first = engine.compile(rule("same_rule", content));
        CompiledRule second = engine.compile(rule("same_rule", content));

        assertThat(second).isSameAs(first);
        assertThat(engine.cacheSize()).isEqualTo(1);
        assertThat(engine.cacheStats().hitCount()).isEqualTo(1);
    }

    @Test
    void cacheIsBoundedAndEvictedRulesCanBeRecompiled() {
        DroolsRuleEngine small = new DroolsRuleEngine(2, Duration.ofMinutes(5));
        CompiledRule first = small.compile(rule("r1", ruleThatSets("r1", "x")));
        small.compile(rule("r2", ruleThatSets("r2", "y")));
        small.compile(rule("r3", ruleThatSets("r3", "z")));

        assertThat(small.cacheSize()).isLessThanOrEqualTo(2);
        // First rule was evicted; a fresh compilation with the same content must still work.
        CompiledRule recompiled = small.compile(rule("r1", ruleThatSets("r1", "x")));
        assertThat(small.execute(recompiled, Map.of(), 10).facts()).containsEntry("r", "x");
        // A handle held before eviction remains executable.
        assertThat(small.execute(first, Map.of(), 10).facts()).containsEntry("r", "x");
    }

    @Test
    void reportsCompilationProblemsWithLocation() {
        StrategyRule broken = rule("broken", "rule \"broken\" when $map : Map() then $map.put(\"x\", true);");

        assertThatThrownBy(() -> engine.compile(broken))
                .isInstanceOf(RuleCompilationException.class)
                .satisfies(error -> {
                    RuleCompilationException compilation = (RuleCompilationException) error;
                    assertThat(compilation.getProblems()).isNotEmpty();
                    assertThat(compilation.getProblems())
                            .extracting(ValidationProblem::field)
                            .containsOnly("rules[broken].content");
                    assertThat(compilation.getProblems())
                            .allSatisfy(problem -> assertThat(problem.message()).isNotBlank());
                });
        assertThat(engine.cacheSize()).isZero();
    }

    @Test
    void enforcesFiringLimitForNonTerminatingRuleSet() {
        CompiledRule loop = engine.compile(rule("loop", """
                rule "loop" when $map : Map() then insert(new HashMap()); end
                """));

        assertThatThrownBy(() -> engine.execute(loop, new HashMap<>(), 25))
                .isInstanceOf(RuleExecutionLimitExceededException.class);
    }

    @Test
    void wrapsConsequenceFailuresWithoutLeakingMessage() {
        CompiledRule boom = engine.compile(rule("explode", """
                rule "explode" when $map : Map() then
                    throw new RuntimeException("secret internal detail");
                end
                """));

        assertThatThrownBy(() -> engine.execute(boom, Map.of(), 10))
                .isInstanceOf(RuleExecutionException.class)
                .satisfies(error -> {
                    RuleExecutionException execution = (RuleExecutionException) error;
                    assertThat(execution.getRuleCode()).isEqualTo("explode");
                    assertThat(execution.getMessage()).isEqualTo("rule execution failed");
                });
    }

    @Test
    void acceptsCompleteDrlFilesWithPackageDeclaration() {
        CompiledRule rule = engine.compile(rule("complete", """
                package com.example.custom;

                import java.util.Map;

                rule "complete_file" when $map : Map() then $map.put("ok", true); end
                """));

        assertThat(engine.execute(rule, Map.of(), 10).facts()).containsEntry("ok", true);
    }

    private StrategyRule rule(String code, String content) {
        return new StrategyRule(code, code, null, RuleType.RULE, content, 0, true);
    }

    private String ruleThatSets(String code, String value) {
        return "rule \"" + code + "\" when $map : Map() then $map.put(\"r\", \"" + value + "\"); end";
    }
}
