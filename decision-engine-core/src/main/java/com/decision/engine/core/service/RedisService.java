package com.decision.engine.core.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Redis服务
 * 用于存储决策结果和缓存
 */
@Service
public class RedisService {

    private static final Logger log = LoggerFactory.getLogger(RedisService.class);

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String DECISION_RESULT_PREFIX = "decision:result:";
    private static final String DECISION_CACHE_PREFIX = "decision:cache:";
    private static final String RULE_CACHE_PREFIX = "rule:cache:";

    /**
     * 存储决策结果
     *
     * @param requestId 请求ID
     * @param result    决策结果
     * @param ttl       过期时间（秒）
     */
    public void storeDecisionResult(String requestId, Map<String, Object> result, long ttl) {
        try {
            String key = DECISION_RESULT_PREFIX + requestId;
            String value = objectMapper.writeValueAsString(result);
            redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(ttl));
            log.info("决策结果已存储到Redis，requestId: {}, ttl: {}秒", requestId, ttl);
        } catch (JsonProcessingException e) {
            log.error("序列化决策结果失败", e);
            throw new RuntimeException("存储决策结果失败", e);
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
            String key = DECISION_RESULT_PREFIX + requestId;
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                return objectMapper.readValue(value.toString(), Map.class);
            }
            return null;
        } catch (JsonProcessingException e) {
            log.error("反序列化决策结果失败", e);
            return null;
        }
    }

    /**
     * 缓存策略包
     *
     * @param packageId 策略包ID
     * @param packageData 策略包数据
     * @param ttl 过期时间（秒）
     */
    public void cacheStrategyPackage(Long packageId, Map<String, Object> packageData, long ttl) {
        try {
            String key = DECISION_CACHE_PREFIX + "package:" + packageId;
            String value = objectMapper.writeValueAsString(packageData);
            redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(ttl));
            log.info("策略包已缓存，packageId: {}, ttl: {}秒", packageId, ttl);
        } catch (JsonProcessingException e) {
            log.error("序列化策略包数据失败", e);
            throw new RuntimeException("缓存策略包失败", e);
        }
    }

    /**
     * 获取缓存的策略包
     *
     * @param packageId 策略包ID
     * @return 策略包数据
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getCachedStrategyPackage(Long packageId) {
        try {
            String key = DECISION_CACHE_PREFIX + "package:" + packageId;
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                return objectMapper.readValue(value.toString(), Map.class);
            }
            return null;
        } catch (JsonProcessingException e) {
            log.error("反序列化策略包数据失败", e);
            return null;
        }
    }

    /**
     * 缓存规则
     *
     * @param ruleKey 规则键
     * @param ruleContent 规则内容
     * @param ttl 过期时间（秒）
     */
    public void cacheRule(String ruleKey, String ruleContent, long ttl) {
        String key = RULE_CACHE_PREFIX + ruleKey;
        redisTemplate.opsForValue().set(key, ruleContent, Duration.ofSeconds(ttl));
        log.info("规则已缓存，ruleKey: {}, ttl: {}秒", ruleKey, ttl);
    }

    /**
     * 获取缓存的规则
     *
     * @param ruleKey 规则键
     * @return 规则内容
     */
    public String getCachedRule(String ruleKey) {
        String key = RULE_CACHE_PREFIX + ruleKey;
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? value.toString() : null;
    }

    /**
     * 删除缓存
     *
     * @param key 缓存键
     */
    public void deleteCache(String key) {
        redisTemplate.delete(key);
        log.info("缓存已删除，key: {}", key);
    }

    /**
     * 检查键是否存在
     *
     * @param key 键
     * @return 是否存在
     */
    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    /**
     * 设置过期时间
     *
     * @param key 键
     * @param timeout 过期时间
     * @param unit 时间单位
     */
    public void expire(String key, long timeout, TimeUnit unit) {
        redisTemplate.expire(key, timeout, unit);
    }

    /**
     * 获取剩余过期时间
     *
     * @param key 键
     * @return 剩余时间（秒）
     */
    public Long getExpire(String key) {
        return redisTemplate.getExpire(key, TimeUnit.SECONDS);
    }
} 