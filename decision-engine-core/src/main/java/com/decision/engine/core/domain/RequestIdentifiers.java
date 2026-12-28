package com.decision.engine.core.domain;

import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;

import java.util.regex.Pattern;

/**
 * Validation for identifiers that end up in cache / storage keys. Restricting the alphabet is a
 * deliberate safety measure against key injection and accidental cross-namespace reads.
 */
public final class RequestIdentifiers {

    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,127}");

    private RequestIdentifiers() {
    }

    public static String requireValid(String requestId) {
        if (requestId == null) {
            throw new InvalidDecisionRequestException("requestId must not be null");
        }
        String trimmed = requestId.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidDecisionRequestException("requestId must not be blank");
        }
        if (!REQUEST_ID.matcher(trimmed).matches()) {
            throw new InvalidDecisionRequestException(
                    "requestId must match " + REQUEST_ID.pattern());
        }
        return trimmed;
    }
}
