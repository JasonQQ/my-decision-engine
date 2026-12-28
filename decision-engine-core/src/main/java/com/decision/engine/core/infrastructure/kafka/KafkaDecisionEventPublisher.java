package com.decision.engine.core.infrastructure.kafka;

import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.port.DecisionEventPublisher;
import com.decision.engine.core.service.DecisionEngineMetrics;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Best-effort Kafka publisher for completed decision outcomes.
 *
 * <p>Events are wrapped in a versioned envelope so consumers can evolve independently from the
 * internal outcome structure. Publishing is asynchronous and never throws into the decision
 * path; failures are logged and counted.</p>
 */
public class KafkaDecisionEventPublisher implements DecisionEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaDecisionEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final Clock clock;
    private final DecisionEngineMetrics metrics;

    public KafkaDecisionEventPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                       ObjectMapper objectMapper,
                                       String topic,
                                       Clock clock,
                                       DecisionEngineMetrics metrics) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
        this.clock = clock;
        this.metrics = metrics;
    }

    @Override
    public void publish(DecisionOutcome outcome) {
        if (outcome == null || !outcome.status().isTerminal()) {
            return;
        }
        try {
            DecisionEvent event = new DecisionEvent(
                    UUID.randomUUID().toString(),
                    "decision.completed",
                    1,
                    clock.instant(),
                    outcome);
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, outcome.requestId(), payload)
                    .addCallback(
                            result -> log.debug(
                                    "Decision event published, requestId={}, partition={}, offset={}",
                                    outcome.requestId(),
                                    result.getRecordMetadata().partition(),
                                    result.getRecordMetadata().offset()),
                            failure -> {
                                metrics.recordEventPublishFailure();
                                log.warn("Decision event publish failed, requestId={}",
                                        outcome.requestId(), failure);
                            });
        } catch (JsonProcessingException | RuntimeException e) {
            metrics.recordEventPublishFailure();
            log.warn("Decision event publish failed, requestId={}", outcome.requestId(), e);
        }
    }

    /**
     * Versioned event envelope.
     */
    public record DecisionEvent(
            String eventId,
            String eventType,
            int eventVersion,
            Instant occurredAt,
            DecisionOutcome payload) {
    }
}
