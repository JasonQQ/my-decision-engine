package com.decision.engine.core.config;

import com.decision.engine.core.infrastructure.async.ThreadPoolDecisionAsyncExecutor;
import com.decision.engine.core.infrastructure.drools.DroolsRuleEngine;
import com.decision.engine.core.infrastructure.kafka.KafkaDecisionEventPublisher;
import com.decision.engine.core.infrastructure.memory.InMemoryDecisionOutcomeStore;
import com.decision.engine.core.infrastructure.memory.InMemoryRequestLock;
import com.decision.engine.core.infrastructure.memory.InMemoryStrategyRegistry;
import com.decision.engine.core.infrastructure.redis.RedisDecisionOutcomeStore;
import com.decision.engine.core.infrastructure.redis.RedisRequestLock;
import com.decision.engine.core.infrastructure.redis.RedisStrategyRegistry;
import com.decision.engine.core.port.DecisionAsyncExecutor;
import com.decision.engine.core.port.DecisionEventPublisher;
import com.decision.engine.core.port.DecisionOutcomeStore;
import com.decision.engine.core.port.RequestLock;
import com.decision.engine.core.port.StrategyRegistry;
import com.decision.engine.core.service.DecisionEngineMetrics;
import com.decision.engine.core.service.DecisionEngineService;
import com.decision.engine.core.service.StrategyExecutor;
import com.decision.engine.core.service.StrategyInputValidator;
import com.decision.engine.core.service.StrategyManagementService;
import com.decision.engine.core.service.StrategyValidator;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Clock;

/**
 * Wires the decision engine runtime. Infrastructure adapters are selected explicitly via
 * {@code decision.engine.infrastructure=redis|memory}; production defaults to Redis.
 */
@Configuration
@EnableConfigurationProperties(DecisionEngineProperties.class)
public class DecisionEngineConfiguration {

    @Bean
    public DroolsRuleEngine droolsRuleEngine(DecisionEngineProperties properties) {
        return new DroolsRuleEngine(
                properties.getDrools().getCacheSize(),
                properties.getDrools().getCacheTtl());
    }

    @Bean
    public StrategyInputValidator strategyInputValidator(DecisionEngineProperties properties) {
        return new StrategyInputValidator(properties.getMaxInputEntries());
    }

    @Bean
    public StrategyValidator strategyValidator(DroolsRuleEngine ruleEngine,
                                               DecisionEngineProperties properties) {
        return new StrategyValidator(
                ruleEngine,
                properties.getValidation().getMaxRules(),
                properties.getValidation().getMaxRuleContentLength(),
                properties.getValidation().getMaxInputVariables());
    }

    @Bean
    public StrategyExecutor strategyExecutor(DroolsRuleEngine ruleEngine,
                                             DecisionEngineProperties properties) {
        return new StrategyExecutor(ruleEngine, properties.getExecution().getMaxFirings());
    }

    @Bean
    public DecisionEngineMetrics decisionEngineMetrics(ObjectProvider<MeterRegistry> registries) {
        MeterRegistry registry = registries.getIfUnique();
        if (registry == null) {
            registry = new SimpleMeterRegistry();
        }
        return new DecisionEngineMetrics(registry);
    }

    @Bean
    public StrategyManagementService strategyManagementService(StrategyRegistry registry,
                                                               StrategyValidator validator) {
        return new StrategyManagementService(registry, validator, Clock.systemUTC());
    }

    @Bean
    public DecisionEngineService decisionEngineService(StrategyRegistry strategyRegistry,
                                                       StrategyExecutor strategyExecutor,
                                                       StrategyInputValidator inputValidator,
                                                       DecisionOutcomeStore outcomeStore,
                                                       RequestLock requestLock,
                                                       DecisionEventPublisher eventPublisher,
                                                       DecisionAsyncExecutor asyncExecutor,
                                                       DecisionEngineMetrics metrics,
                                                       DecisionEngineProperties properties) {
        return new DecisionEngineService(
                strategyRegistry,
                strategyExecutor,
                inputValidator,
                outcomeStore,
                requestLock,
                eventPublisher,
                asyncExecutor,
                metrics,
                properties,
                Clock.systemUTC());
    }

    @Bean(destroyMethod = "close")
    public DecisionAsyncExecutor decisionAsyncExecutor(DecisionEngineProperties properties) {
        return new ThreadPoolDecisionAsyncExecutor(properties.getAsync());
    }

    // ---------------------------------------------------------------------
    // Infrastructure: in-memory (tests / local single-node)
    // ---------------------------------------------------------------------

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "memory")
    public StrategyRegistry inMemoryStrategyRegistry() {
        return new InMemoryStrategyRegistry();
    }

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "memory")
    public DecisionOutcomeStore inMemoryDecisionOutcomeStore() {
        return new InMemoryDecisionOutcomeStore();
    }

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "memory")
    public RequestLock inMemoryRequestLock() {
        return new InMemoryRequestLock();
    }

    // ---------------------------------------------------------------------
    // Infrastructure: Redis (production default)
    // ---------------------------------------------------------------------

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "redis", matchIfMissing = true)
    public StrategyRegistry redisStrategyRegistry(StringRedisTemplate redisTemplate,
                                                  ObjectMapper objectMapper,
                                                  DecisionEngineProperties properties) {
        return new RedisStrategyRegistry(redisTemplate, objectMapper, properties.getKeyPrefix());
    }

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "redis", matchIfMissing = true)
    public DecisionOutcomeStore redisDecisionOutcomeStore(StringRedisTemplate redisTemplate,
                                                          ObjectMapper objectMapper,
                                                          DecisionEngineProperties properties) {
        return new RedisDecisionOutcomeStore(redisTemplate, objectMapper, properties.getKeyPrefix());
    }

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine", name = "infrastructure",
            havingValue = "redis", matchIfMissing = true)
    public RequestLock redisRequestLock(StringRedisTemplate redisTemplate,
                                        DecisionEngineProperties properties) {
        return new RedisRequestLock(redisTemplate, properties.getKeyPrefix());
    }

    // ---------------------------------------------------------------------
    // Best-effort Kafka event publication
    // ---------------------------------------------------------------------

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine.kafka", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public DecisionEventPublisher kafkaDecisionEventPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                                              ObjectMapper objectMapper,
                                                              DecisionEngineProperties properties,
                                                              DecisionEngineMetrics metrics) {
        return new KafkaDecisionEventPublisher(
                kafkaTemplate,
                objectMapper,
                properties.getKafka().getTopic(),
                Clock.systemUTC(),
                metrics);
    }

    @Bean
    @ConditionalOnProperty(prefix = "decision.engine.kafka", name = "enabled",
            havingValue = "false")
    public DecisionEventPublisher noopDecisionEventPublisher() {
        return outcome -> {
            // Event publication intentionally disabled.
        };
    }
}
