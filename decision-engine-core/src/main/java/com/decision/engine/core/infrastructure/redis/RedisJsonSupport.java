package com.decision.engine.core.infrastructure.redis;

import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.exception.DecisionEngineException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shared JSON (de)serialisation for Redis adapters.
 */
final class RedisJsonSupport {

    private RedisJsonSupport() {
    }

    static String write(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new DecisionEngineException(ErrorCode.INTERNAL_ERROR,
                    "failed to serialise decision engine data", e);
        }
    }

    static <T> T read(ObjectMapper mapper, String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new DecisionEngineException(ErrorCode.INTERNAL_ERROR,
                    "failed to deserialise decision engine data", e);
        }
    }
}
