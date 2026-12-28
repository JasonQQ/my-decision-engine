package com.decision.engine.core.infrastructure.redis;

import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.exception.InfrastructureUnavailableException;
import com.decision.engine.core.port.DecisionOutcomeStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis-backed outcome store. Values are stored as JSON with a TTL; keys are namespaced by the
 * configured prefix so multiple deployments can share a Redis instance safely.
 */
public class RedisDecisionOutcomeStore implements DecisionOutcomeStore {

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;

    public RedisDecisionOutcomeStore(StringRedisTemplate redis,
                                     ObjectMapper objectMapper,
                                     String keyPrefix) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.keyPrefix = keyPrefix + ":outcome:";
    }

    @Override
    public void save(DecisionOutcome outcome, Duration ttl) {
        try {
            redis.opsForValue().set(
                    keyPrefix + outcome.requestId(),
                    RedisJsonSupport.write(objectMapper, outcome),
                    ttl);
        } catch (DataAccessException e) {
            throw new InfrastructureUnavailableException("failed to store decision outcome", e);
        }
    }

    @Override
    public Optional<DecisionOutcome> find(String requestId) {
        try {
            String json = redis.opsForValue().get(keyPrefix + requestId);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(RedisJsonSupport.read(objectMapper, json, DecisionOutcome.class));
        } catch (DataAccessException e) {
            throw new InfrastructureUnavailableException("failed to read decision outcome", e);
        }
    }

    @Override
    public void delete(String requestId) {
        try {
            redis.delete(keyPrefix + requestId);
        } catch (DataAccessException e) {
            throw new InfrastructureUnavailableException("failed to delete decision outcome", e);
        }
    }
}
