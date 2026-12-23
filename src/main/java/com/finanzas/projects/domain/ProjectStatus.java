package com.finanzas.projects.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

public enum ProjectStatus {
    IDEA, PLANNED, IN_PROGRESS, DONE, CANCELLED;

    /** null si no se indicó. */
    public static ProjectStatus parseOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("status", "Valores permitidos: IDEA, PLANNED, IN_PROGRESS, DONE, CANCELLED");
        }
    }
}
