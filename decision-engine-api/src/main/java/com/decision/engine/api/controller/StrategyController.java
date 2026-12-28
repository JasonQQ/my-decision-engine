package com.decision.engine.api.controller;

import com.decision.engine.api.dto.CreateReleaseRequest;
import com.decision.engine.api.dto.DeploymentRequest;
import com.decision.engine.api.dto.ValidationResultResponse;
import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyDraft;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.service.StrategyManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 策略工程生命周期API：发布版本、激活环境、回滚、校验。
 */
@RestController
@RequestMapping("/api/v1/strategies")
@Tag(name = "策略工程")
@Validated
public class StrategyController {

    private static final String ENVIRONMENT_PATTERN = "[A-Za-z0-9][A-Za-z0-9_-]{0,31}";

    private final StrategyManagementService strategyManagementService;

    public StrategyController(StrategyManagementService strategyManagementService) {
        this.strategyManagementService = strategyManagementService;
    }

    @PostMapping("/{projectId}/releases")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "创建不可变策略版本（会执行结构与DRL编译校验）")
    public StrategyRelease createRelease(
            @PathVariable @Positive Long projectId,
            @Valid @RequestBody CreateReleaseRequest request) {
        return strategyManagementService.createRelease(toDraft(projectId, request));
    }

    @GetMapping("/{projectId}/releases")
    @Operation(summary = "列出策略版本（新版本在前）")
    public List<StrategyRelease> listReleases(@PathVariable @Positive Long projectId) {
        return strategyManagementService.listReleases(projectId);
    }

    @GetMapping("/releases/{releaseId}")
    @Operation(summary = "获取策略版本详情")
    public StrategyRelease getRelease(@PathVariable @NotBlank String releaseId) {
        return strategyManagementService.findRelease(releaseId)
                .orElseThrow(() -> new StrategyReleaseNotFoundException(releaseId));
    }

    @PostMapping("/{projectId}/deployments")
    @Operation(summary = "将策略版本激活到指定环境")
    public StrategyDeployment activate(
            @PathVariable @Positive Long projectId,
            @Valid @RequestBody DeploymentRequest request) {
        return strategyManagementService.activate(
                projectId, request.getEnvironment(), request.getReleaseId(), request.getActor());
    }

    @GetMapping("/{projectId}/deployments/active")
    @Operation(summary = "查询环境当前激活的部署")
    public StrategyDeployment activeDeployment(
            @PathVariable @Positive Long projectId,
            @RequestParam @Pattern(regexp = ENVIRONMENT_PATTERN) String environment) {
        return strategyManagementService.activeDeployment(projectId, environment)
                .orElseThrow(() -> new StrategyNotFoundException(projectId, environment));
    }

    @GetMapping("/{projectId}/deployments")
    @Operation(summary = "查询环境部署历史（旧部署在前）")
    public List<StrategyDeployment> deploymentHistory(
            @PathVariable @Positive Long projectId,
            @RequestParam @Pattern(regexp = ENVIRONMENT_PATTERN) String environment) {
        return strategyManagementService.deploymentHistory(projectId, environment);
    }

    @PostMapping("/{projectId}/rollback")
    @Operation(summary = "回滚到该环境上一个不同的策略版本（追加一条部署记录）")
    public StrategyDeployment rollback(
            @PathVariable @Positive Long projectId,
            @RequestParam @Pattern(regexp = ENVIRONMENT_PATTERN) String environment,
            @RequestParam @NotBlank @Size(max = 100) String actor) {
        return strategyManagementService.rollback(projectId, environment, actor);
    }

    @PostMapping("/{projectId}/validate")
    @Operation(summary = "仅校验策略草稿，不落库")
    public ValidationResultResponse validate(
            @PathVariable @Positive Long projectId,
            @Valid @RequestBody CreateReleaseRequest request) {
        List<ValidationProblem> problems =
                strategyManagementService.validate(toDraft(projectId, request));
        return new ValidationResultResponse(problems.isEmpty(), problems);
    }

    private StrategyDraft toDraft(Long projectId, CreateReleaseRequest request) {
        return new StrategyDraft(
                projectId,
                request.getVersion(),
                request.getName(),
                request.getDescription(),
                request.getRules(),
                request.getInputVariables(),
                request.getCreatedBy());
    }
}
