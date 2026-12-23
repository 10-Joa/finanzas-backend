package com.finanzas.installments.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** Sin interés, o cuota fija con una tasa efectiva anual. */
public enum InterestType {
    NONE, RATE;

    /** Sin valor es {@link #NONE}. */
    public static InterestType parseOrDefault(String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("interestType", "El interés debe ser NONE o RATE");
        }
    }
}
