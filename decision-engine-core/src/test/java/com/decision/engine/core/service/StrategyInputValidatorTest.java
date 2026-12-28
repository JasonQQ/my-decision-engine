package com.decision.engine.core.service;

import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.VariableType;
import com.decision.engine.core.domain.exception.InputValidationException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrategyInputValidatorTest {

    private final StrategyInputValidator validator = new StrategyInputValidator(10);

    private final List<InputVariable> variables = List.of(
            new InputVariable("age", VariableType.INTEGER, true, null, null),
            new InputVariable("income", VariableType.DECIMAL, false, null, null),
            new InputVariable("tier", VariableType.STRING, false, "basic", null),
            new InputVariable("vip", VariableType.BOOLEAN, false, false, null),
            new InputVariable("birthDate", VariableType.DATE, false, null, null));

    @Test
    void normalisesDeclaredTypesAndAppliesDefaults() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("age", 25.0);
        raw.put("income", 50000);
        raw.put("birthDate", "1990-05-01");
        raw.put("extra", "passed through");

        Map<String, Object> prepared = validator.prepare(variables, raw);

        assertThat(prepared.get("age")).isInstanceOf(Integer.class).isEqualTo(25);
        assertThat(prepared.get("income")).isInstanceOf(Double.class).isEqualTo(50000.0);
        assertThat(prepared.get("tier")).isEqualTo("basic");
        assertThat(prepared.get("vip")).isEqualTo(false);
        assertThat(prepared.get("birthDate")).isEqualTo("1990-05-01");
        assertThat(prepared.get("extra")).isEqualTo("passed through");
        // input is not mutated
        assertThat(raw).doesNotContainKey("tier");
    }

    @Test
    void reportsMissingRequiredInput() {
        assertThatThrownBy(() -> validator.prepare(variables, Map.of()))
                .isInstanceOf(InputValidationException.class)
                .satisfies(error -> {
                    InputValidationException validation = (InputValidationException) error;
                    assertThat(validation.getProblems())
                            .extracting(ValidationProblem::field)
                            .containsExactly("inputParams.age");
                });
    }

    @Test
    void reportsTypeMismatchesForDeclaredInputs() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("age", "twenty five");
        raw.put("birthDate", "not-a-date");

        assertThatThrownBy(() -> validator.prepare(variables, raw))
                .isInstanceOf(InputValidationException.class)
                .satisfies(error -> {
                    InputValidationException validation = (InputValidationException) error;
                    assertThat(validation.getProblems())
                            .extracting(ValidationProblem::field)
                            .containsExactlyInAnyOrder(
                                    "inputParams.age", "inputParams.birthDate");
                });
    }

    @Test
    void rejectsOversizedInputMaps() {
        StrategyInputValidator small = new StrategyInputValidator(2);
        Map<String, Object> raw = new HashMap<>();
        raw.put("a", 1);
        raw.put("b", 2);
        raw.put("c", 3);

        assertThatThrownBy(() -> small.prepare(List.of(), raw))
                .isInstanceOf(InputValidationException.class)
                .satisfies(error -> assertThat(((InputValidationException) error).getProblems())
                        .extracting(ValidationProblem::field)
                        .containsExactly("inputParams"));
    }

    @Test
    void keepsOptionalInputAbsentWhenNoDefaultExists() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("age", 30);

        Map<String, Object> prepared = validator.prepare(variables, raw);

        assertThat(prepared).containsEntry("age", 30).doesNotContainKey("income");
    }
}
