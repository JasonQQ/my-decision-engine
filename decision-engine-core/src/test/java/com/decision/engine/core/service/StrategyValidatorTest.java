package com.decision.engine.core.service;

import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.VariableType;
import com.decision.engine.core.infrastructure.drools.DroolsRuleEngine;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StrategyValidatorTest {

    private final DroolsRuleEngine ruleEngine = new DroolsRuleEngine(16, Duration.ofMinutes(5));
    private final StrategyValidator validator = new StrategyValidator(ruleEngine, 20, 10_000, 50);

    @Test
    void acceptsValidDraft() {
        assertThat(validator.validate(draft("1.0.0", "tester", List.of(rule("r1", validRule("r1"))),
                List.of()))).isEmpty();
    }

    @Test
    void reportsAllStructuralProblemsAtOnce() {
        StrategyDraft draft = new StrategyDraft(
                1L,
                "bad version!",
                null,
                null,
                List.of(
                        rule("duplicate", validRule("duplicate")),
                        rule("duplicate", validRule("duplicate")),
                        new StrategyRule("broken", "broken", null, RuleType.RULE,
                                "rule \"broken\" when $map : Map() then", 0, true)),
                List.of(),
                "tester");

        List<ValidationProblem> problems = validator.validate(draft);

        assertThat(problems).extracting(ValidationProblem::field)
                .contains("version", "rules[1].code", "rules[broken].content");
    }

    @Test
    void rejectsDraftWithoutEnabledRules() {
        StrategyDraft draft = draft("1.0.0", "tester", List.of(
                new StrategyRule("r1", "r1", null, RuleType.RULE,
                        validRule("r1"), 0, false)), List.of());

        assertThat(validator.validate(draft))
                .extracting(ValidationProblem::field)
                .contains("rules");
    }

    @Test
    void validatesInputDefaultsAgainstDeclaredType() {
        StrategyDraft draft = draft("1.0.0", "tester", List.of(rule("r1", validRule("r1"))),
                List.of(new InputVariable("age", VariableType.INTEGER, false, "not-a-number", null)));

        assertThat(validator.validate(draft))
                .extracting(ValidationProblem::field)
                .contains("inputVariables[0].defaultValue");
    }

    @Test
    void rejectsBlankVersionAndMissingCreator() {
        StrategyDraft draft = draft(" ", null, List.of(rule("r1", validRule("r1"))), List.of());

        assertThat(validator.validate(draft))
                .extracting(ValidationProblem::field)
                .contains("version", "createdBy");
    }

    private StrategyDraft draft(String version, String createdBy, List<StrategyRule> rules,
                                List<InputVariable> inputs) {
        return new StrategyDraft(1L, version, "test", "test strategy", rules, inputs, createdBy);
    }

    private StrategyRule rule(String code, String content) {
        return new StrategyRule(code, code, null, RuleType.RULE, content, 0, true);
    }

    private String validRule(String name) {
        return "rule \"" + name + "\" when $map : Map() then $map.put(\"ok\", true); end";
    }
}
