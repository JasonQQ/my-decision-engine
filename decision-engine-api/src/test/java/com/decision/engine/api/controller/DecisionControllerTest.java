package com.decision.engine.api.controller;

import com.decision.engine.api.dto.DecisionRequest;
import com.decision.engine.core.service.DecisionEngineService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 决策控制器测试
 * 使用Mockito进行单元测试，不加载Spring上下文
 */
@ExtendWith(MockitoExtension.class)
public class DecisionControllerTest {

    @Mock
    private DecisionEngineService decisionEngineService;

    @InjectMocks
    private DecisionController decisionController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    public void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(decisionController).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    public void testExecuteDecision() throws Exception {
        // 准备测试数据
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 25);
        inputParams.put("income", 50000);
        inputParams.put("creditScore", 750);

        DecisionRequest request = DecisionRequest.builder()
                .requestId("test-request-001")
                .inputParams(inputParams)
                .build();

        // Mock DecisionEngineService
        Map<String, Object> mockResult = new HashMap<>();
        mockResult.put("loanApproved", true);
        mockResult.put("interestRate", 3.5);
        mockResult.put("maxAmount", 500000);
        
        when(decisionEngineService.executeDecision(eq(1L), eq(inputParams)))
            .thenReturn(mockResult);

        // 执行测试
        mockMvc.perform(post("/api/v1/decision/execute/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("test-request-001"))
                .andExpect(jsonPath("$.projectId").value(1))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.result.loanApproved").value(true));

        // 验证service被调用
        verify(decisionEngineService, times(1)).executeDecision(eq(1L), eq(inputParams));
    }

    @Test
    public void testExecuteDecisionAsync() throws Exception {
        // 准备测试数据
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 30);
        inputParams.put("income", 60000);
        inputParams.put("creditScore", 800);

        DecisionRequest request = DecisionRequest.builder()
                .requestId("test-request-002")
                .inputParams(inputParams)
                .build();

        // Mock DecisionEngineService
        CompletableFuture<Map<String, Object>> mockFuture = CompletableFuture.completedFuture(new HashMap<>());
        when(decisionEngineService.executeDecisionAsync(eq(1L), eq(inputParams)))
            .thenReturn(mockFuture);

        // 执行测试
        mockMvc.perform(post("/api/v1/decision/execute-async/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestId").value("test-request-002"))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // 验证service被调用
        verify(decisionEngineService, times(1)).executeDecisionAsync(eq(1L), eq(inputParams));
    }

    @Test
    public void testGetDecisionResult() throws Exception {
        // Mock DecisionEngineService
        Map<String, Object> mockResult = new HashMap<>();
        mockResult.put("status", "SUCCESS");
        mockResult.put("loanApproved", true);
        
        when(decisionEngineService.getDecisionResult("test-request-001"))
            .thenReturn(mockResult);

        // 执行测试
        mockMvc.perform(get("/api/v1/decision/result/test-request-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("test-request-001"))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        // 验证service被调用
        verify(decisionEngineService, times(1)).getDecisionResult("test-request-001");
    }

    @Test
    public void testGetDecisionResultNotFound() throws Exception {
        // Mock DecisionEngineService返回null
        when(decisionEngineService.getDecisionResult("non-existent-request"))
            .thenReturn(null);

        // 执行测试
        mockMvc.perform(get("/api/v1/decision/result/non-existent-request"))
                .andExpect(status().isNotFound());

        // 验证service被调用
        verify(decisionEngineService, times(1)).getDecisionResult("non-existent-request");
    }

    @Test
    public void testHealth() throws Exception {
        // 执行测试 - 健康检查不需要mock
        mockMvc.perform(get("/api/v1/decision/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("Decision Engine API"));
    }

    @Test
    public void testExecuteDecisionWithError() throws Exception {
        // 准备测试数据
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 25);

        DecisionRequest request = DecisionRequest.builder()
                .requestId("test-request-error")
                .inputParams(inputParams)
                .build();

        // Mock DecisionEngineService抛出异常
        when(decisionEngineService.executeDecision(eq(1L), eq(inputParams)))
            .thenThrow(new RuntimeException("决策执行失败"));

        // 执行测试
        mockMvc.perform(post("/api/v1/decision/execute/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.requestId").value("test-request-error"))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("决策执行失败"));

        // 验证service被调用
        verify(decisionEngineService, times(1)).executeDecision(eq(1L), eq(inputParams));
    }
}
