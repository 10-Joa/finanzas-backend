package com.finanzas.savings.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

public enum DatePrecision {
    MONTH, DAY;

    /** null si no se indicó. */
    public static DatePrecision parseOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("datePrecision", "Valores permitidos: MONTH, DAY");
        }
    }
}
