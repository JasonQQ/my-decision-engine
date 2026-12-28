package com.decision.engine.sdk.client;

import com.decision.engine.sdk.config.SdkConfig;
import com.decision.engine.sdk.exception.DecisionEngineSdkException;
import com.decision.engine.sdk.model.DecisionResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Thread-safe HTTP client for the Decision Engine API.
 *
 * <p>Uses JDK {@link HttpClient} (no Spring dependency). Connect and request timeouts are taken
 * from {@link SdkConfig}, transient failures (connection errors, 429, 5xx) are retried with
 * exponential backoff, and every request carries the caller's requestId so retries are safe:
 * the engine deduplicates by requestId.</p>
 */
public class DecisionEngineClient {

    private static final Logger log = LoggerFactory.getLogger(DecisionEngineClient.class);

    private static final Set<Integer> RETRYABLE_STATUSES = Set.of(429, 500, 502, 503, 504);
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<Map<String, Object>>> ERROR_LIST_TYPE =
            new TypeReference<>() {
            };

    private final SdkConfig config;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    public DecisionEngineClient(SdkConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        config.validate();
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.baseUrl = stripTrailingSlash(config.getApiUrl());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(config.getConnectTimeout()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Executes a decision synchronously.
     *
     * @return the decision output map (empty when the strategy produced no outputs)
     */
    public Map<String, Object> executeDecision(Long projectId, String requestId,
                                               Map<String, Object> inputParams) {
        String body = requestBody(requestId, inputParams);
        HttpResponse<String> response = sendWithRetry("POST",
                "/api/" + config.getApiVersion() + "/decision/execute/" + projectId,
                body, Set.of(200));
        JsonNode root = parse(response.body(), response.statusCode());
        String status = text(root, "status");
        if (!"SUCCESS".equals(status)) {
            throw errorFrom(status, root, response.statusCode());
        }
        JsonNode resultNode = root.get("result");
        if (resultNode == null || resultNode.isNull()) {
            return Collections.emptyMap();
        }
        return objectMapper.convertValue(resultNode, MAP_TYPE);
    }

    /**
     * Submits an asynchronous decision. Accepts 202 (processing) and 200 (idempotent replay
     * of an already terminal request).
     */
    public void executeDecisionAsync(Long projectId, String requestId,
                                     Map<String, Object> inputParams) {
        String body = requestBody(requestId, inputParams);
        HttpResponse<String> response = sendWithRetry("POST",
                "/api/" + config.getApiVersion() + "/decision/execute-async/" + projectId,
                body, Set.of(200, 202));
        log.debug("Async decision accepted, requestId={}, httpStatus={}",
                requestId, response.statusCode());
    }

    /**
     * Fetches the current state of a decision.
     *
     * @return {@code null} when the result does not exist or has expired (HTTP 404)
     */
    public DecisionResult getDecisionResult(String requestId) {
        HttpResponse<String> response = sendWithRetry("GET",
                "/api/" + config.getApiVersion() + "/decision/result/" + requestId,
                null, Set.of(200, 404));
        if (response.statusCode() == 404) {
            return null;
        }
        return toDecisionResult(parse(response.body(), response.statusCode()));
    }

    private String requestBody(String requestId, Map<String, Object> inputParams) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId must not be blank");
        }
        if (inputParams == null) {
            throw new IllegalArgumentException("inputParams must not be null");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestId", requestId);
        body.put("inputParams", inputParams);
        if (config.getDefaultEnvironment() != null) {
            body.put("environment", config.getDefaultEnvironment());
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new DecisionEngineSdkException("failed to serialise request", e);
        }
    }

    private HttpResponse<String> sendWithRetry(String method, String path, String body,
                                               Set<Integer> acceptedStatuses) {
        int maxAttempts = config.getMaxRetries() + 1;
        RuntimeException lastTransportFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpRequest request = newRequest(method, path, body);
                HttpResponse<String> response =
                        httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (acceptedStatuses.contains(status)) {
                    return response;
                }
                if (RETRYABLE_STATUSES.contains(status) && attempt < maxAttempts) {
                    log.debug("Retryable HTTP status {} for {} {} (attempt {}/{})",
                            status, method, path, attempt, maxAttempts);
                    backoff(attempt);
                    continue;
                }
                throw errorFrom(null, safeParse(response.body()), status);
            } catch (IOException e) {
                lastTransportFailure = new DecisionEngineSdkException(
                        "decision engine request failed: " + e.getMessage(), e);
                if (attempt < maxAttempts) {
                    log.debug("Transient transport failure for {} {} (attempt {}/{})",
                            method, path, attempt, maxAttempts, e);
                    backoff(attempt);
                    continue;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DecisionEngineSdkException("decision engine request interrupted", e);
            }
        }
        throw lastTransportFailure;
    }

    private HttpRequest newRequest(String method, String path, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofMillis(config.getReadTimeout()))
                .header("Accept", "application/json")
                .header("User-Agent", config.getUserAgent());
        if (config.getAuthToken() != null && !config.getAuthToken().isBlank()) {
            builder.header("Authorization", "Bearer " + config.getAuthToken());
        }
        if ("GET".equals(method)) {
            builder.GET();
        } else {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        }
        return builder.build();
    }

    private void backoff(int attempt) {
        long delay = config.getRetryInterval() * (1L << Math.min(attempt - 1, 10));
        delay = Math.min(delay, 10_000L);
        if (delay <= 0) {
            return;
        }
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DecisionEngineSdkException("decision engine retry interrupted", e);
        }
    }

    private JsonNode parse(String body, int status) {
        try {
            if (body == null || body.isBlank()) {
                throw new DecisionEngineSdkException(
                        "empty response body (HTTP " + status + ")", status, "HTTP_" + status);
            }
            return objectMapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new DecisionEngineSdkException(
                    "invalid JSON response (HTTP " + status + ")", status, "HTTP_" + status);
        }
    }

    private JsonNode safeParse(String body) {
        try {
            if (body == null || body.isBlank()) {
                return null;
            }
            return objectMapper.readTree(body);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private DecisionEngineSdkException errorFrom(String status, JsonNode root, int httpStatus) {
        String errorCode = root == null ? null : text(root, "errorCode");
        String errorMessage = root == null ? null : text(root, "errorMessage");
        if (errorCode == null) {
            errorCode = "HTTP_" + httpStatus;
        }
        if (errorMessage == null || errorMessage.isBlank()) {
            errorMessage = "decision engine returned HTTP " + httpStatus
                    + (status == null ? "" : " (status " + status + ")");
        }
        return new DecisionEngineSdkException(errorMessage, httpStatus, errorCode);
    }

    private DecisionResult toDecisionResult(JsonNode root) {
        Map<String, Object> result = null;
        JsonNode resultNode = root.get("result");
        if (resultNode != null && !resultNode.isNull()) {
            result = objectMapper.convertValue(resultNode, MAP_TYPE);
        }
        List<Map<String, Object>> errors = List.of();
        JsonNode errorsNode = root.get("errors");
        if (errorsNode != null && errorsNode.isArray()) {
            errors = objectMapper.convertValue(errorsNode, ERROR_LIST_TYPE);
        }
        return new DecisionResult(
                text(root, "requestId"),
                longValue(root, "projectId"),
                text(root, "environment"),
                text(root, "status"),
                result,
                text(root, "errorCode"),
                text(root, "errorMessage"),
                errors,
                intValue(root, "firedRules"),
                longValue(root, "durationMs"),
                text(root, "strategyReleaseId"),
                text(root, "strategyVersion"));
    }

    private static String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }

    private static Long longValue(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asLong();
    }

    private static Integer intValue(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asInt();
    }

    private static String stripTrailingSlash(String url) {
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
