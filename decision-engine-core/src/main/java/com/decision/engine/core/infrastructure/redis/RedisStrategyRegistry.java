package com.decision.engine.core.infrastructure.redis;

import com.decision.engine.core.domain.StrategyDeployment;
import com.decision.engine.core.domain.StrategyRelease;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.InfrastructureUnavailableException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.port.StrategyRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Redis-backed strategy registry.
 *
 * <p>Layout (all keys prefixed by {@code keyPrefix}):</p>
 * <pre>
 *   :strategy:release:{releaseId}                 JSON release
 *   :strategy:project:{projectId}:versions        hash version -&gt; releaseId
 *   :strategy:project:{projectId}:releases        set of releaseIds
 *   :strategy:active:{projectId}:{env}            JSON active deployment
 *   :strategy:history:{projectId}:{env}           list of JSON deployments (oldest first)
 * </pre>
 *
 * <p>Release insertion (version uniqueness + storage) and activation (history append + active
 * pointer) are executed as Lua scripts so concurrent writers cannot observe partially applied
 * state.</p>
 */
public class RedisStrategyRegistry implements StrategyRegistry {

    private static final DefaultRedisScript<Long> ADD_RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 1 then return 0 end "
                    + "if redis.call('EXISTS', KEYS[2]) == 1 then return -1 end "
                    + "redis.call('HSET', KEYS[1], ARGV[1], ARGV[2]) "
                    + "redis.call('SET', KEYS[2], ARGV[3]) "
                    + "redis.call('SADD', KEYS[3], ARGV[2]) "
                    + "return 1",
            Long.class);

    private static final DefaultRedisScript<Long> ACTIVATE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('EXISTS', KEYS[3]) == 0 then return 0 end "
                    + "redis.call('RPUSH', KEYS[2], ARGV[1]) "
                    + "redis.call('LTRIM', KEYS[2], -200, -1) "
                    + "redis.call('SET', KEYS[1], ARGV[1]) "
                    + "return 1",
            Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String prefix;

    public RedisStrategyRegistry(StringRedisTemplate redis, ObjectMapper objectMapper, String keyPrefix) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.prefix = keyPrefix + ":strategy:";
    }

    @Override
    public void addRelease(StrategyRelease release) {
        Long result = dataAccess("addRelease", () -> redis.execute(
                ADD_RELEASE_SCRIPT,
                List.of(versionHashKey(release.projectId()),
                        releaseKey(release.releaseId()),
                        releaseSetKey(release.projectId())),
                release.version(), release.releaseId(),
                RedisJsonSupport.write(objectMapper, release)));
        if (result == null) {
            throw new InfrastructureUnavailableException("strategy registry addRelease returned null", null);
        }
        if (result == 0L) {
            throw new DuplicateStrategyVersionException(release.projectId(), release.version());
        }
        if (result < 0L) {
            throw new InfrastructureUnavailableException(
                    "strategy release id already exists: " + release.releaseId(), null);
        }
    }

    @Override
    public Optional<StrategyRelease> findRelease(String releaseId) {
        String json = dataAccess("findRelease", () -> redis.opsForValue().get(releaseKey(releaseId)));
        return json == null
                ? Optional.empty()
                : Optional.of(RedisJsonSupport.read(objectMapper, json, StrategyRelease.class));
    }

    @Override
    public Optional<StrategyRelease> findByVersion(Long projectId, String version) {
        Object releaseId = dataAccess("findByVersion",
                () -> redis.opsForHash().get(versionHashKey(projectId), version));
        if (releaseId == null) {
            return Optional.empty();
        }
        return findRelease(releaseId.toString());
    }

    @Override
    public List<StrategyRelease> listReleases(Long projectId) {
        Set<String> releaseIds = dataAccess("listReleases",
                () -> redis.opsForSet().members(releaseSetKey(projectId)));
        if (releaseIds == null || releaseIds.isEmpty()) {
            return List.of();
        }
        List<String> keys = new ArrayList<>(releaseIds.size());
        for (String releaseId : releaseIds) {
            keys.add(releaseKey(releaseId));
        }
        List<String> values = dataAccess("listReleases", () -> redis.opsForValue().multiGet(keys));
        List<StrategyRelease> releases = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null) {
                    releases.add(RedisJsonSupport.read(objectMapper, value, StrategyRelease.class));
                }
            }
        }
        releases.sort(Comparator.comparing(StrategyRelease::createdAt).reversed());
        return releases;
    }

    @Override
    public StrategyDeployment activate(StrategyDeployment deployment) {
        StrategyRelease release = findRelease(deployment.releaseId())
                .filter(candidate -> candidate.projectId().equals(deployment.projectId()))
                .orElseThrow(() -> new StrategyReleaseNotFoundException(deployment.releaseId()));
        Long result = dataAccess("activate", () -> redis.execute(
                ACTIVATE_SCRIPT,
                List.of(activeKey(deployment.projectId(), deployment.environment()),
                        historyKey(deployment.projectId(), deployment.environment()),
                        releaseKey(release.releaseId())),
                RedisJsonSupport.write(objectMapper, deployment)));
        if (result == null || result == 0L) {
            throw new StrategyReleaseNotFoundException(deployment.releaseId());
        }
        return deployment;
    }

    @Override
    public Optional<StrategyDeployment> activeDeployment(Long projectId, String environment) {
        String json = dataAccess("activeDeployment",
                () -> redis.opsForValue().get(activeKey(projectId, environment)));
        return json == null
                ? Optional.empty()
                : Optional.of(RedisJsonSupport.read(objectMapper, json, StrategyDeployment.class));
    }

    @Override
    public List<StrategyDeployment> deploymentHistory(Long projectId, String environment) {
        List<String> entries = dataAccess("deploymentHistory",
                () -> redis.opsForList().range(historyKey(projectId, environment), 0, -1));
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }
        List<StrategyDeployment> history = new ArrayList<>(entries.size());
        for (String entry : entries) {
            history.add(RedisJsonSupport.read(objectMapper, entry, StrategyDeployment.class));
        }
        return history;
    }

    private <T> T dataAccess(String operation, java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (InfrastructureUnavailableException e) {
            throw e;
        } catch (DataAccessException e) {
            throw new InfrastructureUnavailableException(
                    "strategy registry " + operation + " failed", e);
        }
    }

    private String releaseKey(String releaseId) {
        return prefix + "release:" + releaseId;
    }

    private String versionHashKey(Long projectId) {
        return prefix + "project:" + projectId + ":versions";
    }

    private String releaseSetKey(Long projectId) {
        return prefix + "project:" + projectId + ":releases";
    }

    private String activeKey(Long projectId, String environment) {
        return prefix + "active:" + projectId + ":" + environment;
    }

    private String historyKey(Long projectId, String environment) {
        return prefix + "history:" + projectId + ":" + environment;
    }
}
