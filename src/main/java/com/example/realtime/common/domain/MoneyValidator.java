package com.example.realtime.common.domain;

import java.math.BigDecimal;
import java.util.Objects;

public final class MoneyValidator {

    private static final int MAX_INTEGER_DIGITS = 17;
    private static final int MAX_FRACTION_DIGITS = 2;

    private MoneyValidator() {
    }

    public static void validate(BigDecimal value, String fieldName) {
        Objects.requireNonNull(value, fieldName + " must not be null");

        BigDecimal normalized = value.stripTrailingZeros();
        int fractionDigits = Math.max(normalized.scale(), 0);
        int integerDigits = normalized.precision() - normalized.scale();

        if (fractionDigits > MAX_FRACTION_DIGITS) {
            throw new IllegalArgumentException(fieldName + " must not exceed 2 fraction digits");
        }
        if (integerDigits > MAX_INTEGER_DIGITS) {
            throw new IllegalArgumentException(fieldName + " must not exceed 17 integer digits");
        }
    }
}
