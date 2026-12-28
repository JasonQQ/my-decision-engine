package com.decision.engine.api.controller;

import com.decision.engine.api.dto.DecisionRequest;
import com.decision.engine.api.dto.DecisionResponse;
import com.decision.engine.core.config.DecisionEngineProperties;
import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.exception.DecisionResultNotFoundException;
import com.decision.engine.core.service.DecisionEngineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Positive;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 决策执行API.
 */
@RestController
@RequestMapping("/api/v1/decision")
@Tag(name = "决策执行")
@Validated
public class DecisionController {

    private final DecisionEngineService decisionEngineService;
    private final DecisionEngineProperties properties;

    public DecisionController(DecisionEngineService decisionEngineService,
                              DecisionEngineProperties properties) {
        this.decisionEngineService = decisionEngineService;
        this.properties = properties;
    }

    @PostMapping("/execute/{projectId}")
    @Operation(summary = "同步执行决策（幂等：相同requestId返回同一结果）")
    public DecisionResponse executeDecision(
            @PathVariable @Positive Long projectId,
            @Valid @RequestBody DecisionRequest request) {
        DecisionOutcome outcome =
                decisionEngineService.execute(toCommand(projectId, request));
        return DecisionResponse.from(outcome);
    }

    @PostMapping("/execute-async/{projectId}")
    @Operation(summary = "异步执行决策；返回202与requestId，通过结果接口轮询")
    public ResponseEntity<DecisionResponse> executeDecisionAsync(
            @PathVariable @Positive Long projectId,
            @Valid @RequestBody DecisionRequest request) {
        DecisionOutcome outcome =
                decisionEngineService.submitAsync(toCommand(projectId, request));
        HttpStatus status = outcome.status().isTerminal() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(DecisionResponse.from(outcome));
    }

    @GetMapping("/result/{requestId}")
    @Operation(summary = "查询决策结果")
    public DecisionResponse getDecisionResult(@PathVariable @NotBlank String requestId) {
        DecisionOutcome outcome = decisionEngineService.findOutcome(requestId)
                .orElseThrow(() -> new DecisionResultNotFoundException(requestId));
        return DecisionResponse.from(outcome);
    }

    @GetMapping("/health")
    @Operation(summary = "健康检查（轻量存活探针）")
    public Map<String, Object> health() {
        Map<String, Object> health = new LinkedHashMap<>();
        health.put("status", "UP");
        health.put("service", "Decision Engine API");
        health.put("version", "1.0.0");
        health.put("environment", properties.getDefaultEnvironment());
        return health;
    }

    private DecisionCommand toCommand(Long projectId, DecisionRequest request) {
        String environment = request.getEnvironment() == null || request.getEnvironment().isBlank()
                ? properties.getDefaultEnvironment()
                : request.getEnvironment();
        return new DecisionCommand(
                request.getRequestId(),
                projectId,
                environment,
                request.getInputParams(),
                request.getUserId(),
                request.getBusinessId(),
                request.getClientIp());
    }
}
