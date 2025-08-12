package com.decision.engine.core.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Kafka消息服务
 * 用于异步消息处理
 */
@Service
public class KafkaMessageService {

    private static final Logger log = LoggerFactory.getLogger(KafkaMessageService.class);

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    // 主题定义
    public static final String TOPIC_DECISION_REQUEST = "decision.request";
    public static final String TOPIC_DECISION_RESULT = "decision.result";
    public static final String TOPIC_STRATEGY_PUBLISH = "strategy.publish";
    public static final String TOPIC_STRATEGY_DEPLOY = "strategy.deploy";

    /**
     * 发送决策请求消息
     *
     * @param requestId 请求ID
     * @param requestData 请求数据
     */
    public void sendDecisionRequest(String requestId, Map<String, Object> requestData) {
        sendMessage(TOPIC_DECISION_REQUEST, requestId, requestData);
    }

    /**
     * 发送决策结果消息
     *
     * @param requestId 请求ID
     * @param resultData 结果数据
     */
    public void sendDecisionResult(String requestId, Map<String, Object> resultData) {
        sendMessage(TOPIC_DECISION_RESULT, requestId, resultData);
    }

    /**
     * 发送策略发布消息
     *
     * @param packageId 策略包ID
     * @param publishData 发布数据
     */
    public void sendStrategyPublish(Long packageId, Map<String, Object> publishData) {
        sendMessage(TOPIC_STRATEGY_PUBLISH, packageId.toString(), publishData);
    }

    /**
     * 发送策略部署消息
     *
     * @param packageId 策略包ID
     * @param deployData 部署数据
     */
    public void sendStrategyDeploy(Long packageId, Map<String, Object> deployData) {
        sendMessage(TOPIC_STRATEGY_DEPLOY, packageId.toString(), deployData);
    }

    /**
     * 发送消息
     *
     * @param topic 主题
     * @param key 键
     * @param data 数据
     */
    private void sendMessage(String topic, String key, Map<String, Object> data) {
        try {
            String message = objectMapper.writeValueAsString(data);
            
            kafkaTemplate.send(topic, key, message)
                .addCallback(
                    result -> log.info("消息发送成功，topic: {}, key: {}, partition: {}, offset: {}", 
                            topic, key, result.getRecordMetadata().partition(), 
                            result.getRecordMetadata().offset()),
                    ex -> log.error("消息发送失败，topic: {}, key: {}", topic, key, ex)
                );
            
        } catch (JsonProcessingException e) {
            log.error("序列化消息数据失败", e);
            throw new RuntimeException("发送消息失败", e);
        }
    }

    /**
     * 同步发送消息
     *
     * @param topic 主题
     * @param key 键
     * @param data 数据
     * @return 发送结果
     */
    public SendResult<String, String> sendMessageSync(String topic, String key, Map<String, Object> data) {
        try {
            String message = objectMapper.writeValueAsString(data);
            return kafkaTemplate.send(topic, key, message).get();
        } catch (Exception e) {
            log.error("同步发送消息失败，topic: {}, key: {}", topic, key, e);
            throw new RuntimeException("同步发送消息失败", e);
        }
    }

    /**
     * 发送消息（带回调）
     *
     * @param topic 主题
     * @param key 键
     * @param data 数据
     * @param callback 回调函数
     */
    public void sendMessageWithCallback(String topic, String key, Map<String, Object> data, 
                                     MessageCallback callback) {
        try {
            String message = objectMapper.writeValueAsString(data);
            
            kafkaTemplate.send(topic, key, message)
                .addCallback(
                    result -> {
                        log.info("消息发送成功，topic: {}, key: {}", topic, key);
                        if (callback != null) {
                            callback.onSuccess(result);
                        }
                    },
                    ex -> {
                        log.error("消息发送失败，topic: {}, key: {}", topic, key, ex);
                        if (callback != null) {
                            callback.onFailure(ex);
                        }
                    }
                );
            
        } catch (JsonProcessingException e) {
            log.error("序列化消息数据失败", e);
            if (callback != null) {
                callback.onFailure(e);
            }
        }
    }

    /**
     * 消息回调接口
     */
    public interface MessageCallback {
        void onSuccess(SendResult<String, String> result);
        void onFailure(Throwable ex);
    }
} 