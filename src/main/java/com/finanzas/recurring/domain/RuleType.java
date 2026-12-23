package com.finanzas.recurring.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** Qué genera la regla: un ingreso (sueldo) o un egreso (gimnasio, luz). Las transferencias no se repiten solas. */
public enum RuleType {
    INCOME, EXPENSE;

    public static RuleType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("type", "El tipo es obligatorio (INCOME o EXPENSE)");
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("type", "El tipo debe ser INCOME o EXPENSE");
        }
    }
}
