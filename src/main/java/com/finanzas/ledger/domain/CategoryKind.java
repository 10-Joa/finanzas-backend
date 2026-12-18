package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** Si una categoría clasifica ingresos o egresos. */
public enum CategoryKind {
    INCOME, EXPENSE;

    /** Obligatorio: lanza un error de validación del campo si falta o no es válido. */
    public static CategoryKind parse(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, "El tipo de categoría es obligatorio (INCOME o EXPENSE)");
        }
        return parseOptional(value, field);
    }

    /** Opcional (por ejemplo, un filtro): null devuelve null; un texto inválido lanza un error de validación. */
    public static CategoryKind parseOptional(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "El tipo debe ser INCOME o EXPENSE");
        }
    }
}
