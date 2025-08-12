package com.decision.engine.core.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * DecisionEngineService集成测试类
 */
@ExtendWith(MockitoExtension.class)
public class DecisionEngineServiceTest {

    @Mock
    private DroolsRuleService droolsRuleService;

    @Mock
    private RedisService redisService;

    @Mock
    private KafkaMessageService kafkaMessageService;

    private DecisionEngineService decisionEngineService;

    @BeforeEach
    public void setUp() {
        decisionEngineService = new DecisionEngineService();
        // 使用反射设置mock依赖
        try {
            java.lang.reflect.Field droolsField = DecisionEngineService.class.getDeclaredField("droolsRuleService");
            droolsField.setAccessible(true);
            droolsField.set(decisionEngineService, droolsRuleService);

            java.lang.reflect.Field redisField = DecisionEngineService.class.getDeclaredField("redisService");
            redisField.setAccessible(true);
            redisField.set(decisionEngineService, redisService);

            java.lang.reflect.Field kafkaField = DecisionEngineService.class.getDeclaredField("kafkaMessageService");
            kafkaField.setAccessible(true);
            kafkaField.set(decisionEngineService, kafkaMessageService);
        } catch (Exception e) {
            throw new RuntimeException("设置mock依赖失败", e);
        }
    }

    @Test
    public void testExecuteDecision() {
        // 准备测试数据
        Long projectId = 1L;
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 25);
        inputParams.put("income", 50000);
        inputParams.put("creditScore", 750);

        // 执行决策
        Map<String, Object> result = decisionEngineService.executeDecision(projectId, inputParams);

        // 验证结果
        assertNotNull(result);
        // 现在应该返回默认的业务逻辑结果
        assertEquals(true, result.get("loanApproved"));
        assertEquals(3.5, result.get("interestRate"));
        assertEquals(500000, result.get("maxAmount"));

        // 验证Redis存储被调用
        verify(redisService, times(1)).storeDecisionResult(anyString(), anyMap(), anyLong());

        // 验证Kafka消息发送被调用
        verify(kafkaMessageService, times(1)).sendDecisionResult(anyString(), anyMap());
    }

    @Test
    public void testExecuteDecisionWithError() {
        // 准备测试数据
        Long projectId = 1L;
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 25);
        inputParams.put("income", 50000);
        inputParams.put("creditScore", 750);

        // Mock Redis服务抛出异常
        doThrow(new RuntimeException("Redis服务异常"))
            .when(redisService).storeDecisionResult(anyString(), anyMap(), anyLong());

        // 执行决策 - 应该抛出异常
        assertThrows(RuntimeException.class, () -> {
            decisionEngineService.executeDecision(projectId, inputParams);
        });

        // 验证Kafka消息发送被调用
        verify(kafkaMessageService, times(1)).sendDecisionResult(anyString(), anyMap());
    }

    @Test
    public void testExecuteDecisionAsync() {
        // 准备测试数据
        Long projectId = 1L;
        Map<String, Object> inputParams = new HashMap<>();
        inputParams.put("age", 30);
        inputParams.put("income", 60000);
        inputParams.put("creditScore", 800);

        // 执行异步决策
        CompletableFuture<Map<String, Object>> future = decisionEngineService.executeDecisionAsync(projectId, inputParams);

        // 验证异步执行
        assertNotNull(future);
        try {
            Map<String, Object> result = future.get();
            assertNotNull(result);
            assertEquals(true, result.get("loanApproved"));
            assertEquals(3.5, result.get("interestRate"));
            assertEquals(600000, result.get("maxAmount"));
        } catch (Exception e) {
            fail("异步执行失败: " + e.getMessage());
        }

        // 验证Kafka消息发送被调用
        verify(kafkaMessageService, times(1)).sendDecisionRequest(anyString(), anyMap());
    }

    @Test
    public void testGetDecisionResult() {
        // 准备测试数据
        String requestId = "test-request-004";
        Map<String, Object> storedResult = new HashMap<>();
        storedResult.put("status", "SUCCESS");
        storedResult.put("result", Map.of("approved", true));

        // Mock Redis获取结果
        when(redisService.getDecisionResult(requestId))
            .thenReturn(storedResult);

        // 获取决策结果
        Map<String, Object> result = decisionEngineService.getDecisionResult(requestId);

        // 验证结果
        assertNotNull(result);
        assertEquals("SUCCESS", result.get("status"));
        assertEquals(requestId, result.get("requestId"));
    }

    @Test
    public void testGetDecisionResultNotFound() {
        // 准备测试数据
        String requestId = "test-request-005";

        // Mock Redis获取结果返回null
        when(redisService.getDecisionResult(requestId))
            .thenReturn(null);

        // 获取决策结果
        Map<String, Object> result = decisionEngineService.getDecisionResult(requestId);

        // 验证结果
        assertNotNull(result);
        assertEquals("NOT_FOUND", result.get("status"));
        assertEquals(requestId, result.get("requestId"));
    }
} 