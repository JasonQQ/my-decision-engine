package com.decision.engine.sdk.client;

import com.decision.engine.sdk.config.SdkConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 决策引擎客户端
 * 负责与决策引擎API通信
 */
public class DecisionEngineClient {

    private static final Logger log = LoggerFactory.getLogger(DecisionEngineClient.class);

    private final SdkConfig config;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public DecisionEngineClient(SdkConfig config) {
        this.config = config;
        this.restTemplate = createRestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * 执行决策
     *
     * @param projectId 策略工程ID
     * @param requestId 请求ID
     * @param inputParams 输入参数
     * @return 决策结果
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> executeDecision(Long projectId, String requestId, Map<String, Object> inputParams) {
        try {
            String url = buildUrl("/api/" + config.getApiVersion() + "/decision/execute/" + projectId);
            
            Map<String, Object> request = new HashMap<>();
            request.put("requestId", requestId);
            request.put("inputParams", inputParams);
            
            HttpHeaders headers = createHeaders();
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> responseBody = response.getBody();
                if ("SUCCESS".equals(responseBody.get("status"))) {
                    return (Map<String, Object>) responseBody.get("result");
                } else {
                    throw new RuntimeException("决策执行失败: " + responseBody.get("errorMessage"));
                }
            } else {
                throw new RuntimeException("决策执行失败，HTTP状态码: " + response.getStatusCode());
            }
            
        } catch (Exception e) {
            log.error("执行决策失败，projectId: {}, requestId: {}", projectId, requestId, e);
            throw new RuntimeException("执行决策失败: " + e.getMessage(), e);
        }
    }

    /**
     * 异步执行决策
     *
     * @param projectId 策略工程ID
     * @param requestId 请求ID
     * @param inputParams 输入参数
     */
    public void executeDecisionAsync(Long projectId, String requestId, Map<String, Object> inputParams) {
        try {
            String url = buildUrl("/api/" + config.getApiVersion() + "/decision/execute-async/" + projectId);
            
            Map<String, Object> request = new HashMap<>();
            request.put("requestId", requestId);
            request.put("inputParams", inputParams);
            
            HttpHeaders headers = createHeaders();
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            
            if (response.getStatusCode() != HttpStatus.ACCEPTED) {
                throw new RuntimeException("异步决策请求失败，HTTP状态码: " + response.getStatusCode());
            }
            
            log.info("异步决策请求已提交，requestId: {}", requestId);
            
        } catch (Exception e) {
            log.error("异步执行决策失败，projectId: {}, requestId: {}", projectId, requestId, e);
            throw new RuntimeException("异步执行决策失败: " + e.getMessage(), e);
        }
    }

    /**
     * 获取决策结果
     *
     * @param requestId 请求ID
     * @return 决策结果
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getDecisionResult(String requestId) {
        try {
            String url = buildUrl("/api/" + config.getApiVersion() + "/decision/result/" + requestId);
            
            HttpHeaders headers = createHeaders();
            HttpEntity<Void> entity = new HttpEntity<>(headers);
            
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, entity, Map.class);
            
            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> responseBody = response.getBody();
                if ("SUCCESS".equals(responseBody.get("status"))) {
                    return (Map<String, Object>) responseBody.get("result");
                } else {
                    log.warn("决策结果查询失败，requestId: {}, status: {}", requestId, responseBody.get("status"));
                    return null;
                }
            } else if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
                log.warn("决策结果不存在，requestId: {}", requestId);
                return null;
            } else {
                throw new RuntimeException("获取决策结果失败，HTTP状态码: " + response.getStatusCode());
            }
            
        } catch (Exception e) {
            log.error("获取决策结果失败，requestId: {}", requestId, e);
            throw new RuntimeException("获取决策结果失败: " + e.getMessage(), e);
        }
    }

    /**
     * 创建RestTemplate
     */
    private RestTemplate createRestTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        
        // 设置超时时间
        restTemplate.getInterceptors().add((request, body, execution) -> {
            request.getHeaders().set("User-Agent", config.getUserAgent());
            return execution.execute(request, body);
        });
        
        return restTemplate;
    }

    /**
     * 创建请求头
     */
    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        
        if (config.getAuthToken() != null) {
            headers.set("Authorization", "Bearer " + config.getAuthToken());
        }
        
        return headers;
    }

    /**
     * 构建URL
     */
    private String buildUrl(String path) {
        return config.getApiUrl() + path;
    }

    /**
     * 关闭客户端
     */
    public void close() {
        // 清理资源
        log.info("决策引擎客户端已关闭");
    }
} 