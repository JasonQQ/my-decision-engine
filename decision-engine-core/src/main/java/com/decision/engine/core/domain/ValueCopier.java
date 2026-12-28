package com.decision.engine.core.domain;

import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Defensive copies for JSON-like values (maps, lists, sets and arrays). Rules mutate the fact
 * map they are given, so callers' inputs must never be handed to the rule engine directly.
 */
public final class ValueCopier {

    private ValueCopier() {
    }

    public static Map<String, Object> immutableDeepCopy(Map<String, Object> source) {
        if (source == null) {
            throw new InvalidDecisionRequestException("inputParams must not be null");
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (entry.getKey() == null) {
                throw new InvalidDecisionRequestException("inputParams must not contain null keys");
            }
            copy.put(entry.getKey(), deepCopy(entry.getValue(), true));
        }
        return Collections.unmodifiableMap(copy);
    }

    public static Map<String, Object> mutableDeepCopy(Map<String, Object> source) {
        if (source == null) {
            throw new InvalidDecisionRequestException("inputParams must not be null");
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            if (entry.getKey() == null) {
                throw new InvalidDecisionRequestException("inputParams must not contain null keys");
            }
            copy.put(entry.getKey(), deepCopy(entry.getValue(), false));
        }
        return copy;
    }

    private static Object deepCopy(Object value, boolean immutable) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(deepCopy(entry.getKey(), immutable), deepCopy(entry.getValue(), immutable));
            }
            return immutable ? Collections.unmodifiableMap(copy) : copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object item : list) {
                copy.add(deepCopy(item, immutable));
            }
            return immutable ? Collections.unmodifiableList(copy) : copy;
        }
        if (value instanceof Set<?> set) {
            Set<Object> copy = new LinkedHashSet<>();
            for (Object item : set) {
                copy.add(deepCopy(item, immutable));
            }
            return immutable ? Collections.unmodifiableSet(copy) : copy;
        }
        if (value instanceof Object[] array) {
            List<Object> copy = new ArrayList<>(array.length);
            for (Object item : array) {
                copy.add(deepCopy(item, immutable));
            }
            return immutable ? Collections.unmodifiableList(copy) : copy;
        }
        return value;
    }
}
