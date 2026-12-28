package com.decision.engine.api.controller;

import com.decision.engine.api.error.GlobalExceptionHandler;
import com.decision.engine.core.config.DecisionEngineProperties;
import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.DecisionStatus;
import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.DecisionInProgressException;
import com.decision.engine.core.domain.exception.InfrastructureUnavailableException;
import com.decision.engine.core.domain.exception.InputValidationException;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.service.DecisionEngineService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DecisionControllerTest {

    @Mock
    private DecisionEngineService decisionEngineService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private DecisionEngineProperties properties;

    @BeforeEach
    void setUp() {
        properties = new DecisionEngineProperties();
        DecisionController controller = new DecisionController(decisionEngineService, properties);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void executesDecisionSynchronously() throws Exception {
        DecisionOutcome outcome = outcome("req-1", 1L, DecisionStatus.SUCCESS);
        when(decisionEngineService.execute(any())).thenReturn(outcome);

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-1", Map.of("age", 25), null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("req-1"))
                .andExpect(jsonPath("$.projectId").value(1))
                .andExpect(jsonPath("$.environment").value("prod"))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.result.approved").value(true))
                .andExpect(jsonPath("$.strategyVersion").value("1.0.0"))
                .andExpect(jsonPath("$.firedRules").value(1));

        ArgumentCaptor<DecisionCommand> captor = ArgumentCaptor.forClass(DecisionCommand.class);
        verify(decisionEngineService).execute(captor.capture());
        assertThat(captor.getValue().environment()).isEqualTo("prod");
        assertThat(captor.getValue().inputParams()).containsEntry("age", 25);
    }

    @Test
    void passesExplicitEnvironmentToTheEngine() throws Exception {
        when(decisionEngineService.execute(any()))
                .thenReturn(outcome("req-env", 1L, DecisionStatus.SUCCESS));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-env", Map.of(), "test")))
                .andExpect(status().isOk());

        ArgumentCaptor<DecisionCommand> captor = ArgumentCaptor.forClass(DecisionCommand.class);
        verify(decisionEngineService).execute(captor.capture());
        assertThat(captor.getValue().environment()).isEqualTo("test");
    }

    @Test
    void returnsAcceptedForNewAsyncDecision() throws Exception {
        when(decisionEngineService.submitAsync(any()))
                .thenReturn(outcome("req-async", 1L, DecisionStatus.PROCESSING));

        mockMvc.perform(post("/api/v1/decision/execute-async/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-async", Map.of("age", 25), null)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestId").value("req-async"))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
    }

    @Test
    void returnsOkWhenAsyncRequestReplaysTerminalOutcome() throws Exception {
        when(decisionEngineService.submitAsync(any()))
                .thenReturn(outcome("req-done", 1L, DecisionStatus.SUCCESS));

        mockMvc.perform(post("/api/v1/decision/execute-async/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-done", Map.of(), null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    void returnsStoredResult() throws Exception {
        when(decisionEngineService.findOutcome("req-1"))
                .thenReturn(Optional.of(outcome("req-1", 1L, DecisionStatus.SUCCESS)));

        mockMvc.perform(get("/api/v1/decision/result/req-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("req-1"))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.result.approved").value(true));
    }

    @Test
    void returns404WhenResultDoesNotExist() throws Exception {
        when(decisionEngineService.findOutcome("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/decision/result/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("DECISION_RESULT_NOT_FOUND"));
    }

    @Test
    void rejectsInvalidRequestBodyWithFieldErrors() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestId", "");
        body.put("inputParams", Map.of("age", 25));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errors[0].field").value("requestId"));

        verify(decisionEngineService, never()).execute(any());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    @Test
    void mapsStrategyNotFoundTo404() throws Exception {
        when(decisionEngineService.execute(any()))
                .thenThrow(new StrategyNotFoundException(1L, "prod"));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-missing", Map.of(), null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("STRATEGY_NOT_FOUND"));
    }

    @Test
    void mapsInputValidationTo400WithProblems() throws Exception {
        when(decisionEngineService.execute(any())).thenThrow(new InputValidationException(
                List.of(new ValidationProblem("inputParams.age", "is required"))));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-invalid-input", Map.of(), null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INPUT_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("inputParams.age"));
    }

    @Test
    void mapsInProgressTo409() throws Exception {
        when(decisionEngineService.execute(any()))
                .thenThrow(new DecisionInProgressException("req-busy"));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-busy", Map.of(), null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DECISION_IN_PROGRESS"));
    }

    @Test
    void mapsInfrastructureFailureTo503WithoutInternalDetails() throws Exception {
        when(decisionEngineService.execute(any())).thenThrow(new InfrastructureUnavailableException(
                "failed to store decision outcome", new RuntimeException("inner")));

        mockMvc.perform(post("/api/v1/decision/execute/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("req-infra", Map.of(), null)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("INFRASTRUCTURE_UNAVAILABLE"))
                .andExpect(jsonPath("$.errorMessage").value("dependency temporarily unavailable"));
    }

    private String requestJson(String requestId, Map<String, Object> input, String environment)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestId", requestId);
        body.put("inputParams", input);
        if (environment != null) {
            body.put("environment", environment);
        }
        return objectMapper.writeValueAsString(body);
    }

    private DecisionOutcome outcome(String requestId, Long projectId, DecisionStatus status) {
        StrategyRelease release = new StrategyRelease(
                "rel-1", projectId, "1.0.0", "test", null,
                List.of(new StrategyRule("r1", "r1", null, RuleType.RULE, "content", 0, true)),
                List.of(), "sha256:abc", "tester", Instant.parse("2026-01-01T00:00:00Z"));
        DecisionCommand command = new DecisionCommand(
                requestId, projectId, "prod", Map.of("age", 25), null, null, null);
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        Instant end = Instant.parse("2026-01-01T00:00:00.010Z");
        return switch (status) {
            case SUCCESS -> DecisionOutcome.success(
                    command, release, Map.of("approved", true), 1, start, end);
            case PROCESSING -> DecisionOutcome.processing(command, release, start);
            case FAILED -> DecisionOutcome.failure(
                    command, release, ErrorCode.RULE_EXECUTION_FAILED, "rule failed", 0, start, end);
        };
    }
}
