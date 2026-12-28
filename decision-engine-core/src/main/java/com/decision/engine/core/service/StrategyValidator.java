package com.decision.engine.core.service;

import com.decision.engine.core.domain.InputValues;
import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.port.RuleEngine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Structural and compile-time validation of a strategy draft.
 *
 * <p>Every problem is reported (not just the first one) with a field path so that strategy
 * authors can fix a whole draft in one pass. Rules are compiled before a release is created,
 * which means a published release is guaranteed to be executable.</p>
 */
public class StrategyValidator {

    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final Pattern RULE_CODE = Pattern.compile("[A-Za-z_][A-Za-z0-9_.-]{0,63}");
    private static final Pattern INPUT_CODE = Pattern.compile("[A-Za-z_][A-Za-z0-9_.-]{0,127}");

    private final RuleEngine ruleEngine;
    private final int maxRules;
    private final int maxRuleContentLength;
    private final int maxInputVariables;

    public StrategyValidator(RuleEngine ruleEngine,
                             int maxRules,
                             int maxRuleContentLength,
                             int maxInputVariables) {
        this.ruleEngine = ruleEngine;
        this.maxRules = maxRules;
        this.maxRuleContentLength = maxRuleContentLength;
        this.maxInputVariables = maxInputVariables;
    }

    public List<ValidationProblem> validate(StrategyDraft draft) {
        List<ValidationProblem> problems = new ArrayList<>();
        if (draft == null) {
            problems.add(new ValidationProblem("draft", "must not be null"));
            return problems;
        }
        if (draft.projectId() == null || draft.projectId() <= 0) {
            problems.add(new ValidationProblem("projectId", "must be a positive number"));
        }
        if (draft.version() == null || draft.version().isBlank()) {
            problems.add(new ValidationProblem("version", "must not be blank"));
        } else if (!VERSION.matcher(draft.version()).matches()) {
            problems.add(new ValidationProblem("version",
                    "must match " + VERSION.pattern()));
        }
        if (draft.name() != null && draft.name().length() > 200) {
            problems.add(new ValidationProblem("name", "must be at most 200 characters"));
        }
        if (draft.description() != null && draft.description().length() > 1000) {
            problems.add(new ValidationProblem("description", "must be at most 1000 characters"));
        }
        if (draft.createdBy() == null || draft.createdBy().isBlank()) {
            problems.add(new ValidationProblem("createdBy", "must not be blank"));
        } else if (draft.createdBy().length() > 100) {
            problems.add(new ValidationProblem("createdBy", "must be at most 100 characters"));
        }

        validateRules(draft.rules(), problems);
        validateInputs(draft.inputVariables(), problems);
        return problems;
    }

    private void validateRules(List<StrategyRule> rules, List<ValidationProblem> problems) {
        if (rules == null || rules.isEmpty()) {
            problems.add(new ValidationProblem("rules", "at least one rule is required"));
            return;
        }
        if (rules.size() > maxRules) {
            problems.add(new ValidationProblem("rules",
                    "must not contain more than " + maxRules + " rules"));
        }
        Set<String> codes = new HashSet<>();
        boolean anyEnabled = false;
        for (int i = 0; i < rules.size(); i++) {
            String path = "rules[" + i + "]";
            StrategyRule rule = rules.get(i);
            if (rule == null) {
                problems.add(new ValidationProblem(path, "must not be null"));
                continue;
            }
            if (rule.code() == null || rule.code().isBlank()) {
                problems.add(new ValidationProblem(path + ".code", "must not be blank"));
            } else if (!RULE_CODE.matcher(rule.code()).matches()) {
                problems.add(new ValidationProblem(path + ".code",
                        "must match " + RULE_CODE.pattern()));
            } else if (!codes.add(rule.code())) {
                problems.add(new ValidationProblem(path + ".code",
                        "duplicate rule code '" + rule.code() + "'"));
            }
            if (rule.name() != null && rule.name().length() > 200) {
                problems.add(new ValidationProblem(path + ".name",
                        "must be at most 200 characters"));
            }
            if (rule.description() != null && rule.description().length() > 500) {
                problems.add(new ValidationProblem(path + ".description",
                        "must be at most 500 characters"));
            }
            if (rule.type() != RuleType.RULE) {
                problems.add(new ValidationProblem(path + ".type",
                        "unsupported rule type; supported types: RULE"));
            }
            boolean contentPresent = rule.content() != null && !rule.content().isBlank();
            if (!contentPresent) {
                problems.add(new ValidationProblem(path + ".content", "must not be blank"));
            } else if (rule.content().length() > maxRuleContentLength) {
                problems.add(new ValidationProblem(path + ".content",
                        "must be at most " + maxRuleContentLength + " characters"));
                contentPresent = false;
            }
            if (rule.isEnabled()) {
                anyEnabled = true;
                if (rule.type() == RuleType.RULE && contentPresent && rule.code() != null) {
                    try {
                        ruleEngine.compile(rule);
                    } catch (RuleCompilationException e) {
                        if (e.getProblems().isEmpty()) {
                            problems.add(new ValidationProblem(path + ".content", e.getMessage()));
                        } else {
                            problems.addAll(e.getProblems());
                        }
                    }
                }
            }
        }
        if (!anyEnabled) {
            problems.add(new ValidationProblem("rules", "at least one enabled rule is required"));
        }
    }

    private void validateInputs(List<InputVariable> variables, List<ValidationProblem> problems) {
        if (variables == null) {
            return;
        }
        if (variables.size() > maxInputVariables) {
            problems.add(new ValidationProblem("inputVariables",
                    "must not contain more than " + maxInputVariables + " entries"));
        }
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < variables.size(); i++) {
            String path = "inputVariables[" + i + "]";
            InputVariable variable = variables.get(i);
            if (variable == null) {
                problems.add(new ValidationProblem(path, "must not be null"));
                continue;
            }
            if (variable.code() == null || variable.code().isBlank()) {
                problems.add(new ValidationProblem(path + ".code", "must not be blank"));
            } else if (!INPUT_CODE.matcher(variable.code()).matches()) {
                problems.add(new ValidationProblem(path + ".code",
                        "must match " + INPUT_CODE.pattern()));
            } else if (!codes.add(variable.code())) {
                problems.add(new ValidationProblem(path + ".code",
                        "duplicate input variable code '" + variable.code() + "'"));
            }
            if (variable.type() == null) {
                problems.add(new ValidationProblem(path + ".type", "must not be null"));
            } else if (variable.defaultValue() != null) {
                try {
                    InputValues.normalize(variable.type(), variable.defaultValue());
                } catch (IllegalArgumentException e) {
                    problems.add(new ValidationProblem(path + ".defaultValue", e.getMessage()));
                }
            }
            if (variable.description() != null && variable.description().length() > 500) {
                problems.add(new ValidationProblem(path + ".description",
                        "must be at most 500 characters"));
            }
        }
    }
}
