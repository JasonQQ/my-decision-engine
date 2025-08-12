package com.decision.engine.sdk.config;



/**
 * SDK配置
 */
public class SdkConfig {

    /**
     * 决策引擎API地址
     */
    private String apiUrl = "http://localhost:8080";

    /**
     * 连接超时时间（毫秒）
     */
    private int connectTimeout = 5000;

    /**
     * 读取超时时间（毫秒）
     */
    private int readTimeout = 30000;

    /**
     * 最大重试次数
     */
    private int maxRetries = 3;

    /**
     * 重试间隔（毫秒）
     */
    private long retryInterval = 1000;

    /**
     * 是否启用日志
     */
    private boolean enableLogging = true;

    /**
     * API版本
     */
    private String apiVersion = "v1";

    /**
     * 认证令牌
     */
    private String authToken;

    /**
     * 用户代理
     */
    private String userAgent = "DecisionEngineSDK/1.0.0";

    // Constructors
    public SdkConfig() {}

    public SdkConfig(String apiUrl, int connectTimeout, int readTimeout, int maxRetries, 
                    long retryInterval, boolean enableLogging, String apiVersion, 
                    String authToken, String userAgent) {
        this.apiUrl = apiUrl;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
        this.maxRetries = maxRetries;
        this.retryInterval = retryInterval;
        this.enableLogging = enableLogging;
        this.apiVersion = apiVersion;
        this.authToken = authToken;
        this.userAgent = userAgent;
    }

    // Getters and Setters
    public String getApiUrl() {
        return apiUrl;
    }

    public void setApiUrl(String apiUrl) {
        this.apiUrl = apiUrl;
    }

    public int getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(int connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public int getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(int readTimeout) {
        this.readTimeout = readTimeout;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public long getRetryInterval() {
        return retryInterval;
    }

    public void setRetryInterval(long retryInterval) {
        this.retryInterval = retryInterval;
    }

    public boolean isEnableLogging() {
        return enableLogging;
    }

    public void setEnableLogging(boolean enableLogging) {
        this.enableLogging = enableLogging;
    }

    public String getApiVersion() {
        return apiVersion;
    }

    public void setApiVersion(String apiVersion) {
        this.apiVersion = apiVersion;
    }

    public String getAuthToken() {
        return authToken;
    }

    public void setAuthToken(String authToken) {
        this.authToken = authToken;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    // Builder pattern
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String apiUrl = "http://localhost:8080";
        private int connectTimeout = 5000;
        private int readTimeout = 30000;
        private int maxRetries = 3;
        private long retryInterval = 1000;
        private boolean enableLogging = true;
        private String apiVersion = "v1";
        private String authToken;
        private String userAgent = "DecisionEngineSDK/1.0.0";

        public Builder apiUrl(String apiUrl) {
            this.apiUrl = apiUrl;
            return this;
        }

        public Builder connectTimeout(int connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        public Builder readTimeout(int readTimeout) {
            this.readTimeout = readTimeout;
            return this;
        }

        public Builder maxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
            return this;
        }

        public Builder retryInterval(long retryInterval) {
            this.retryInterval = retryInterval;
            return this;
        }

        public Builder enableLogging(boolean enableLogging) {
            this.enableLogging = enableLogging;
            return this;
        }

        public Builder apiVersion(String apiVersion) {
            this.apiVersion = apiVersion;
            return this;
        }

        public Builder authToken(String authToken) {
            this.authToken = authToken;
            return this;
        }

        public Builder userAgent(String userAgent) {
            this.userAgent = userAgent;
            return this;
        }

        public SdkConfig build() {
            return new SdkConfig(apiUrl, connectTimeout, readTimeout, maxRetries, 
                               retryInterval, enableLogging, apiVersion, authToken, userAgent);
        }
    }
} 