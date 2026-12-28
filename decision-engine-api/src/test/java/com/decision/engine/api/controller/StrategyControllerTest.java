package com.decision.engine.api.controller;

import com.decision.engine.api.error.GlobalExceptionHandler;
import com.decision.engine.core.domain.RuleType;
import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.StrategyRule;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;
import com.decision.engine.core.domain.exception.StrategyValidationException;
import com.decision.engine.core.service.StrategyManagementService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class StrategyControllerTest {

    @Mock
    private StrategyManagementService strategyManagementService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        StrategyController controller = new StrategyController(strategyManagementService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createsRelease() throws Exception {
        StrategyRelease release = release();
        when(strategyManagementService.createRelease(any())).thenReturn(release);

        mockMvc.perform(post("/api/v1/strategies/1/releases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.releaseId").value("rel-1"))
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.checksum").value("sha256:abc"));
    }

    @Test
    void rejectsInvalidCreateBody() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("createdBy", "alice");
        body.put("rules", List.of());

        mockMvc.perform(post("/api/v1/strategies/1/releases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errors[0].field").value("version"));
    }

    @Test
    void returnsValidationProblemsFromCreateRelease() throws Exception {
        when(strategyManagementService.createRelease(any()))
                .thenThrow(new StrategyValidationException(
                        List.of(new ValidationProblem("rules[0].content", "syntax error"))));

        mockMvc.perform(post("/api/v1/strategies/1/releases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCreateBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("STRATEGY_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("rules[0].content"));
    }

    @Test
    void mapsDuplicateVersionTo409() throws Exception {
        when(strategyManagementService.createRelease(any()))
                .thenThrow(new DuplicateStrategyVersionException(1L, "1.0.0"));

        mockMvc.perform(post("/api/v1/strategies/1/releases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCreateBody()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("STRATEGY_VERSION_EXISTS"));
    }

    @Test
    void listsReleases() throws Exception {
        when(strategyManagementService.listReleases(1L)).thenReturn(List.of(release()));

        mockMvc.perform(get("/api/v1/strategies/1/releases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].releaseId").value("rel-1"));
    }

    @Test
    void returns404ForUnknownRelease() throws Exception {
        when(strategyManagementService.findRelease("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/strategies/releases/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("STRATEGY_RELEASE_NOT_FOUND"));
    }

    @Test
    void activatesReleaseInEnvironment() throws Exception {
        StrategyDeployment deployment = deployment();
        when(strategyManagementService.activate(1L, "prod", "rel-1", "alice"))
                .thenReturn(deployment);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("releaseId", "rel-1");
        body.put("environment", "prod");
        body.put("actor", "alice");
        mockMvc.perform(post("/api/v1/strategies/1/deployments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.releaseId").value("rel-1"))
                .andExpect(jsonPath("$.environment").value("prod"));
    }

    @Test
    void rollsBackEnvironment() throws Exception {
        StrategyDeployment deployment = deployment();
        when(strategyManagementService.rollback(1L, "prod", "ops")).thenReturn(deployment);

        mockMvc.perform(post("/api/v1/strategies/1/rollback")
                        .param("environment", "prod")
                        .param("actor", "ops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.releaseId").value("rel-1"));
    }

    @Test
    void validatesDraftWithoutPersisting() throws Exception {
        when(strategyManagementService.validate(any())).thenReturn(List.of());

        mockMvc.perform(post("/api/v1/strategies/1/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCreateBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.problems").isEmpty());
    }

    @Test
    void returnsActiveDeployment() throws Exception {
        when(strategyManagementService.activeDeployment(eq(1L), eq("prod")))
                .thenReturn(Optional.of(deployment()));

        mockMvc.perform(get("/api/v1/strategies/1/deployments/active")
                        .param("environment", "prod"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deploymentId").value("dep-1"));
    }

    @Test
    void rejectsInvalidEnvironmentParameter() throws Exception {
        when(strategyManagementService.activeDeployment(1L, "bad!env"))
                .thenThrow(new InvalidDecisionRequestException("environment has an invalid format"));

        mockMvc.perform(get("/api/v1/strategies/1/deployments/active")
                        .param("environment", "bad!env"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    private String validCreateBody() throws Exception {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("code", "r1");
        rule.put("type", RuleType.RULE.name());
        rule.put("content", "rule \"r1\" when $map : Map() then $map.put(\"ok\", true); end");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", "1.0.0");
        body.put("name", "test");
        body.put("createdBy", "alice");
        body.put("rules", List.of(rule));
        body.put("inputVariables", List.of());
        return objectMapper.writeValueAsString(body);
    }

    private StrategyRelease release() {
        return new StrategyRelease("rel-1", 1L, "1.0.0", "test", null,
                List.of(new StrategyRule("r1", "r1", null, RuleType.RULE, "content", 0, true)),
                List.of(), "sha256:abc", "alice", Instant.parse("2026-01-01T00:00:00Z"));
    }

    private StrategyDeployment deployment() {
        return new StrategyDeployment("dep-1", 1L, "prod", "rel-1", "1.0.0", "alice",
                Instant.parse("2026-01-01T00:00:00Z"));
    }
}
