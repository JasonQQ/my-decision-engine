package com.decision.engine.sdk;

import com.decision.engine.sdk.client.DecisionEngineClient;
import com.decision.engine.sdk.config.SdkConfig;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.UUID;

/**
 * 决策引擎SDK
 * 提供给应用程序集成的SDK
 */
@Slf4j
public class DecisionEngineSdk {

    private final DecisionEngineClient client;

    /**
     * 构造函数
     *
     * @param config SDK配置
     */
    public DecisionEngineSdk(SdkConfig config) {
        this.client = new DecisionEngineClient(config);
    }

    /**
     * 执行决策
     *
     * @param projectId 策略工程ID
     * @param inputParams 输入参数
     * @return 决策结果
     */
    public Map<String, Object> executeDecision(Long projectId, Map<String, Object> inputParams) {
        String requestId = generateRequestId();
        return client.executeDecision(projectId, requestId, inputParams);
    }

    /**
     * 异步执行决策
     *
     * @param projectId 策略工程ID
     * @param inputParams 输入参数
     * @return 请求ID
     */
    public String executeDecisionAsync(Long projectId, Map<String, Object> inputParams) {
        String requestId = generateRequestId();
        client.executeDecisionAsync(projectId, requestId, inputParams);
        return requestId;
    }

    /**
     * 获取决策结果
     *
     * @param requestId 请求ID
     * @return 决策结果
     */
    public Map<String, Object> getDecisionResult(String requestId) {
        return client.getDecisionResult(requestId);
    }

    /**
     * 生成请求ID
     */
    private String generateRequestId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 关闭SDK
     */
    public void close() {
        if (client != null) {
            client.close();
        }
    }
} 