package com.decision.engine.api.dto;

import java.util.Map;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 决策响应DTO
 */
public class DecisionResponse {

    /**
     * 请求ID
     */
    private String requestId;

    /**
     * 策略工程ID
     */
    private Long projectId;

    /**
     * 状态：SUCCESS-成功，FAILED-失败，PROCESSING-处理中，NOT_FOUND-未找到
     */
    private String status;

    /**
     * 决策结果
     */
    private Map<String, Object> result;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 执行时间（毫秒）
     */
    private Long executionTime;

    /**
     * 响应时间
     */
    private LocalDateTime responseTime = LocalDateTime.now();

    // Constructors
    public DecisionResponse() {}

    public DecisionResponse(String requestId, Long projectId, String status, Map<String, Object> result, 
                          String errorMessage, Long executionTime, LocalDateTime responseTime) {
        this.requestId = requestId;
        this.projectId = projectId;
        this.status = status;
        this.result = result;
        this.errorMessage = errorMessage;
        this.executionTime = executionTime;
        this.responseTime = responseTime;
    }

    // Getters and Setters
    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public void setProjectId(Long projectId) {
        this.projectId = projectId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Map<String, Object> getResult() {
        return result;
    }

    public void setResult(Map<String, Object> result) {
        this.result = result;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Long getExecutionTime() {
        return executionTime;
    }

    public void setExecutionTime(Long executionTime) {
        this.executionTime = executionTime;
    }

    public LocalDateTime getResponseTime() {
        return responseTime;
    }

    public void setResponseTime(LocalDateTime responseTime) {
        this.responseTime = responseTime;
    }

    // Builder pattern
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String requestId;
        private Long projectId;
        private String status;
        private Map<String, Object> result;
        private String errorMessage;
        private Long executionTime;
        private LocalDateTime responseTime = LocalDateTime.now();

        public Builder requestId(String requestId) {
            this.requestId = requestId;
            return this;
        }

        public Builder projectId(Long projectId) {
            this.projectId = projectId;
            return this;
        }

        public Builder status(String status) {
            this.status = status;
            return this;
        }

        public Builder result(Map<String, Object> result) {
            this.result = result;
            return this;
        }

        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        public Builder executionTime(Long executionTime) {
            this.executionTime = executionTime;
            return this;
        }

        public Builder responseTime(LocalDateTime responseTime) {
            this.responseTime = responseTime;
            return this;
        }

        public DecisionResponse build() {
            return new DecisionResponse(requestId, projectId, status, result, errorMessage, executionTime, responseTime);
        }
    }
} 