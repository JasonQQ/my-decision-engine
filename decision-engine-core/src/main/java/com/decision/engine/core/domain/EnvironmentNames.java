package com.decision.engine.core.domain;

import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Environment names are free-form but normalised to lower case and a safe alphabet. They are
 * part of storage keys so they must not contain separators.
 */
public final class EnvironmentNames {

    public static final String DEFAULT = "prod";
    private static final Pattern ENVIRONMENT = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");

    private EnvironmentNames() {
    }

    public static String normalize(String environment) {
        if (environment == null || environment.isBlank()) {
            return DEFAULT;
        }
        String normalized = environment.trim().toLowerCase(Locale.ROOT);
        if (!ENVIRONMENT.matcher(normalized).matches()) {
            throw new InvalidDecisionRequestException(
                    "environment must match " + ENVIRONMENT.pattern());
        }
        return normalized;
    }
}
