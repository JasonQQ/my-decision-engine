package com.decision.engine.api.controller;

import com.decision.engine.api.dto.DecisionRequest;
import com.decision.engine.api.dto.DecisionResponse;
import com.decision.engine.core.service.DecisionEngineService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 决策控制器
 * 提供决策执行API
 */
@RestController
@RequestMapping("/api/v1/decision")
@Api(tags = "决策引擎API")
public class DecisionController {

    private static final Logger log = LoggerFactory.getLogger(DecisionController.class);

    @Autowired
    private DecisionEngineService decisionEngineService;

    /**
     * 执行决策
     *
     * @param projectId 策略工程ID
     * @param request 决策请求
     * @return 决策结果
     */
    @PostMapping("/execute/{projectId}")
    @ApiOperation("执行决策")
    public ResponseEntity<DecisionResponse> executeDecision(
            @PathVariable Long projectId,
            @Valid @RequestBody DecisionRequest request) {
        
        try {
            log.info("收到决策请求，projectId: {}, requestId: {}", projectId, request.getRequestId());
            
            Map<String, Object> result = decisionEngineService.executeDecision(projectId, request.getInputParams());
            
            DecisionResponse response = DecisionResponse.builder()
                    .requestId(request.getRequestId())
                    .projectId(projectId)
                    .status("SUCCESS")
                    .result(result)
                    .build();
            
            log.info("决策执行完成，requestId: {}, projectId: {}", request.getRequestId(), projectId);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("决策执行失败，projectId: {}, requestId: {}", projectId, request.getRequestId(), e);
            
            DecisionResponse response = DecisionResponse.builder()
                    .requestId(request.getRequestId())
                    .projectId(projectId)
                    .status("FAILED")
                    .errorMessage(e.getMessage())
                    .build();
            
            return ResponseEntity.badRequest().body(response);
        }
    }

    /**
     * 异步执行决策
     *
     * @param projectId 策略工程ID
     * @param request 决策请求
     * @return 请求ID
     */
    @PostMapping("/execute-async/{projectId}")
    @ApiOperation("异步执行决策")
    public ResponseEntity<Map<String, String>> executeDecisionAsync(
            @PathVariable Long projectId,
            @Valid @RequestBody DecisionRequest request) {
        
        try {
            log.info("收到异步决策请求，projectId: {}, requestId: {}", projectId, request.getRequestId());
            
            CompletableFuture<Map<String, Object>> future = 
                decisionEngineService.executeDecisionAsync(projectId, request.getInputParams());
            
            Map<String, String> response = Map.of(
                "requestId", request.getRequestId(),
                "projectId", projectId.toString(),
                "status", "PROCESSING",
                "message", "决策请求已提交，请稍后查询结果"
            );
            
            return ResponseEntity.accepted().body(response);
            
        } catch (Exception e) {
            log.error("异步决策请求失败，projectId: {}, requestId: {}", projectId, request.getRequestId(), e);
            
            Map<String, String> response = Map.of(
                "requestId", request.getRequestId(),
                "projectId", projectId.toString(),
                "status", "FAILED",
                "errorMessage", e.getMessage()
            );
            
            return ResponseEntity.badRequest().body(response);
        }
    }

    /**
     * 获取决策结果
     *
     * @param requestId 请求ID
     * @return 决策结果
     */
    @GetMapping("/result/{requestId}")
    @ApiOperation("获取决策结果")
    public ResponseEntity<DecisionResponse> getDecisionResult(@PathVariable String requestId) {
        
        try {
            log.info("查询决策结果，requestId: {}", requestId);
            
            Map<String, Object> result = decisionEngineService.getDecisionResult(requestId);
            
            if (result != null) {
                DecisionResponse response = DecisionResponse.builder()
                        .requestId(requestId)
                        .status("SUCCESS")
                        .result(result)
                        .build();
                
                return ResponseEntity.ok(response);
            } else {
                DecisionResponse response = DecisionResponse.builder()
                        .requestId(requestId)
                        .status("NOT_FOUND")
                        .errorMessage("决策结果不存在或已过期")
                        .build();
                
                return ResponseEntity.notFound().build();
            }
            
        } catch (Exception e) {
            log.error("查询决策结果失败，requestId: {}", requestId, e);
            
            DecisionResponse response = DecisionResponse.builder()
                    .requestId(requestId)
                    .status("ERROR")
                    .errorMessage(e.getMessage())
                    .build();
            
            return ResponseEntity.internalServerError().body(response);
        }
    }

    /**
     * 健康检查
     *
     * @return 健康状态
     */
    @GetMapping("/health")
    @ApiOperation("健康检查")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> health = Map.of(
            "status", "UP",
            "service", "Decision Engine API",
            "version", "1.0.0"
        );
        
        return ResponseEntity.ok(health);
    }
} 