package com.finanzas.savings.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

public enum GoalStatus {
    IDEA, ACTIVE, PAUSED, ACHIEVED, CANCELLED;

    /** null si no se indicó. */
    public static GoalStatus parseOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("status", "Valores permitidos: IDEA, ACTIVE, PAUSED, ACHIEVED, CANCELLED");
        }
    }
}
