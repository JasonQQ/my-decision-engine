package com.decision.engine.core.infrastructure.redis;

import com.decision.engine.core.domain.exception.InfrastructureUnavailableException;
import com.decision.engine.core.port.RequestLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis SET NX PX based request lock with token-checked release (compare-and-delete script), so
 * a slow holder whose lease expired can never delete another holder's lock.
 */
public class RedisRequestLock implements RequestLock {

    private static final Logger log = LoggerFactory.getLogger(RedisRequestLock.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] "
                    + "then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;
    private final String keyPrefix;

    public RedisRequestLock(StringRedisTemplate redis, String keyPrefix) {
        this.redis = redis;
        this.keyPrefix = keyPrefix + ":lock:request:";
    }

    @Override
    public Optional<Handle> tryAcquire(String key, Duration lease) {
        String redisKey = keyPrefix + key;
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redis.opsForValue().setIfAbsent(redisKey, token, lease);
            if (!Boolean.TRUE.equals(acquired)) {
                return Optional.empty();
            }
        } catch (DataAccessException e) {
            throw new InfrastructureUnavailableException("failed to acquire request lock", e);
        }
        return Optional.of(() -> release(redisKey, token));
    }

    private void release(String redisKey, String token) {
        try {
            redis.execute(RELEASE_SCRIPT, List.of(redisKey), token);
        } catch (RuntimeException e) {
            // The lease will expire; never mask the original decision result with a release error.
            log.warn("Failed to release request lock, key={}", redisKey, e);
        }
    }
}
