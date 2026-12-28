package com.decision.engine.core.domain;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

/**
 * Validates and normalises values against their declared {@link VariableType}.
 *
 * <p>Normalisation makes rule authoring predictable: {@code INTEGER} always arrives in the fact
 * map as {@link Integer}, {@code DECIMAL} as {@link Double}, {@code BOOLEAN} as
 * {@link Boolean}, and {@code DATE} as an ISO-8601 {@link String}. DRL rules can therefore use
 * stable casts such as {@code (Double) $map.get("income")}.</p>
 */
public final class InputValues {

    private InputValues() {
    }

    public static Object normalize(VariableType type, Object value) {
        if (type == null) {
            throw new IllegalArgumentException("variable type must not be null");
        }
        if (value == null) {
            return null;
        }
        return switch (type) {
            case STRING -> asString(value);
            case INTEGER -> asInteger(value);
            case DECIMAL -> asDouble(value);
            case BOOLEAN -> asBoolean(value);
            case DATE -> asDate(value);
            case OBJECT -> value;
        };
    }

    private static String asString(Object value) {
        if (value instanceof String s) {
            return s;
        }
        throw mismatch("STRING", value);
    }

    private static Integer asInteger(Object value) {
        if (value instanceof Integer i) {
            return i;
        }
        if (value instanceof Number number) {
            try {
                BigDecimal decimal = toBigDecimal(number);
                return decimal.intValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("expected INTEGER but got non-integral number: " + value);
            }
        }
        throw mismatch("INTEGER", value);
    }

    private static Double asDouble(Object value) {
        if (value instanceof Number number) {
            double d = number.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new IllegalArgumentException("expected finite DECIMAL but got " + value);
            }
            return d;
        }
        throw mismatch("DECIMAL", value);
    }

    private static Boolean asBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        throw mismatch("BOOLEAN", value);
    }

    private static String asDate(Object value) {
        if (value instanceof LocalDate || value instanceof Instant || value instanceof OffsetDateTime) {
            return value.toString();
        }
        if (value instanceof String s) {
            String trimmed = s.trim();
            try {
                LocalDate.parse(trimmed);
                return trimmed;
            } catch (DateTimeParseException ignored) {
                // try date-time formats below
            }
            try {
                return OffsetDateTime.parse(trimmed).toString();
            } catch (DateTimeParseException ignored) {
                // try instant below
            }
            try {
                return Instant.parse(trimmed).toString();
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "expected DATE in ISO-8601 format (yyyy-MM-dd or offset date-time) but got: " + s);
            }
        }
        throw mismatch("DATE", value);
    }

    private static BigDecimal toBigDecimal(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal;
        }
        if (number instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (number instanceof Double || number instanceof Float) {
            double d = number.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new NumberFormatException("not a finite number");
            }
            return BigDecimal.valueOf(d);
        }
        return BigDecimal.valueOf(number.longValue());
    }

    private static IllegalArgumentException mismatch(String expected, Object value) {
        return new IllegalArgumentException(
                "expected " + expected + " but got " + value.getClass().getSimpleName());
    }
}
