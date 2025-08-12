package com.decision.engine.api.dto;

import java.util.Map;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.Map;

/**
 * 决策请求DTO
 */
public class DecisionRequest {

    /**
     * 请求ID
     */
    @NotBlank(message = "请求ID不能为空")
    private String requestId;

    /**
     * 输入参数
     */
    @NotNull(message = "输入参数不能为空")
    private Map<String, Object> inputParams;

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 业务标识
     */
    private String businessId;

    /**
     * 客户端IP
     */
    private String clientIp;

    // Constructors
    public DecisionRequest() {}

    public DecisionRequest(String requestId, Map<String, Object> inputParams, String userId, String businessId, String clientIp) {
        this.requestId = requestId;
        this.inputParams = inputParams;
        this.userId = userId;
        this.businessId = businessId;
        this.clientIp = clientIp;
    }

    // Getters and Setters
    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public Map<String, Object> getInputParams() {
        return inputParams;
    }

    public void setInputParams(Map<String, Object> inputParams) {
        this.inputParams = inputParams;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getBusinessId() {
        return businessId;
    }

    public void setBusinessId(String businessId) {
        this.businessId = businessId;
    }

    public String getClientIp() {
        return clientIp;
    }

    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }

    // Builder pattern
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String requestId;
        private Map<String, Object> inputParams;
        private String userId;
        private String businessId;
        private String clientIp;

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder inputParams(Map<String, Object> inputParams) {
            this.inputParams = inputParams;
            return this;
        }

        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public Builder businessId(String businessId) {
            this.businessId = businessId;
            return this;
        }

        public Builder clientIp(String clientIp) {
            this.clientIp = clientIp;
            return this;
        }

        public DecisionRequest build() {
            return new DecisionRequest(requestId, inputParams, userId, businessId, clientIp);
        }
    }
} 