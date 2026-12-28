package com.decision.engine.core.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Typed configuration for the decision engine runtime.
 */
@Data
@ConfigurationProperties(prefix = "decision.engine")
public class DecisionEngineProperties {

    /**
     * {@code redis} (default, production) or {@code memory} (tests / local development).
     */
    private String infrastructure = "redis";

    /** Prefix for every key written to Redis. */
    private String keyPrefix = "decision-engine";

    /** Environment used when a request does not specify one. */
    private String defaultEnvironment = "prod";

    /** How long a decision outcome is kept for result lookup and idempotent replay. */
    private Duration outcomeTtl = Duration.ofHours(24);

    /**
     * Lease of the per-requestId lock. Must be longer than the worst-case execution time; a
     * crashed worker's lock is released automatically when the lease expires.
     */
    private Duration requestLockLease = Duration.ofMinutes(5);

    /** Maximum number of top-level input entries accepted for a decision. */
    private int maxInputEntries = 200;

    private Drools drools = new Drools();
    private Execution execution = new Execution();
    private Validation validation = new Validation();
    private Async async = new Async();
    private Kafka kafka = new Kafka();

    @Data
    public static class Drools {
        /** Maximum number of compiled rules kept in memory. */
        private int cacheSize = 100;
        /** Compiled rules not used for this long are evicted. */
        private Duration cacheTtl = Duration.ofHours(1);
    }

    @Data
    public static class Execution {
        /** Hard limit of rule firings across all rules of one strategy execution. */
        private int maxFirings = 10_000;
    }

    @Data
    public static class Validation {
        private int maxRules = 200;
        private int maxRuleContentLength = 100_000;
        private int maxInputVariables = 500;
    }

    @Data
    public static class Async {
        private int corePoolSize = 4;
        private int maxPoolSize = 8;
        private int queueCapacity = 200;
        private int awaitTerminationSeconds = 30;
    }

    @Data
    public static class Kafka {
        private boolean enabled = true;
        private String topic = "decision.result";
    }
}
