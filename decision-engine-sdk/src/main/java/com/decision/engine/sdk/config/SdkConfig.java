package com.decision.engine.sdk.config;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * Immutable-by-convention SDK configuration. All timeouts and retry settings configured here
 * are actually applied by {@code DecisionEngineClient} (the previous implementation silently
 * ignored them).
 */
public class SdkConfig {

    private static final Pattern API_VERSION = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,15}");
    private static final Pattern ENVIRONMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,31}");

    /** Base URL of the Decision Engine API, e.g. {@code https://decision.example.com}. */
    private String apiUrl = "http://localhost:8080";

    /** TCP connect timeout in milliseconds. */
    private int connectTimeout = 5000;

    /** Per-request timeout (time to first response) in milliseconds. */
    private int readTimeout = 30000;

    /** Number of retries after the first attempt for transient failures. */
    private int maxRetries = 3;

    /** Base retry backoff in milliseconds (exponential, no jitter). */
    private long retryInterval = 1000;

    /** Kept for configuration compatibility; verbose HTTP logging is not enabled by default. */
    private boolean enableLogging = true;

    /** API version path segment, e.g. {@code v1}. */
    private String apiVersion = "v1";

    /** Optional bearer token. */
    private String authToken;

    /** HTTP User-Agent header. */
    private String userAgent = "DecisionEngineSDK/1.0.0";

    /** Optional default environment sent with every request. */
    private String defaultEnvironment;

    public SdkConfig() {
    }

    public SdkConfig(String apiUrl, int connectTimeout, int readTimeout, int maxRetries,
                     long retryInterval, boolean enableLogging, String apiVersion,
                     String authToken, String userAgent) {
        this(apiUrl, connectTimeout, readTimeout, maxRetries, retryInterval, enableLogging,
                apiVersion, authToken, userAgent, null);
    }

    public SdkConfig(String apiUrl, int connectTimeout, int readTimeout, int maxRetries,
                     long retryInterval, boolean enableLogging, String apiVersion,
                     String authToken, String userAgent, String defaultEnvironment) {
        this.apiUrl = apiUrl;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
        this.maxRetries = maxRetries;
        this.retryInterval = retryInterval;
        this.enableLogging = enableLogging;
        this.apiVersion = apiVersion;
        this.authToken = authToken;
        this.userAgent = userAgent;
        this.defaultEnvironment = defaultEnvironment;
        validate();
    }

    /** Validates the configuration eagerly so misconfiguration fails at construction time. */
    public void validate() {
        if (apiUrl == null || apiUrl.isBlank()) {
            throw new IllegalArgumentException("apiUrl must not be blank");
        }
        URI uri;
        try {
            uri = URI.create(apiUrl);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("apiUrl is not a valid URI: " + apiUrl, e);
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new IllegalArgumentException("apiUrl must use http or https: " + apiUrl);
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("apiUrl must contain a host: " + apiUrl);
        }
        if (connectTimeout <= 0) {
            throw new IllegalArgumentException("connectTimeout must be positive");
        }
        if (readTimeout <= 0) {
            throw new IllegalArgumentException("readTimeout must be positive");
        }
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        if (retryInterval < 0) {
            throw new IllegalArgumentException("retryInterval must not be negative");
        }
        if (apiVersion == null || !API_VERSION.matcher(apiVersion).matches()) {
            throw new IllegalArgumentException("apiVersion has an invalid format");
        }
        if (defaultEnvironment != null && !ENVIRONMENT.matcher(defaultEnvironment).matches()) {
            throw new IllegalArgumentException("defaultEnvironment has an invalid format");
        }
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalArgumentException("userAgent must not be blank");
        }
    }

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

    public String getDefaultEnvironment() {
        return defaultEnvironment;
    }

    public void setDefaultEnvironment(String defaultEnvironment) {
        this.defaultEnvironment = defaultEnvironment;
    }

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
        private String defaultEnvironment;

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

        public Builder defaultEnvironment(String defaultEnvironment) {
            this.defaultEnvironment = defaultEnvironment;
            return this;
        }

        public SdkConfig build() {
            return new SdkConfig(apiUrl, connectTimeout, readTimeout, maxRetries,
                    retryInterval, enableLogging, apiVersion, authToken, userAgent,
                    defaultEnvironment);
        }
    }
}
