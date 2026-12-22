package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** POSTED: ya ocurrió y cuenta en saldos y reportes. PLANNED: pendiente o programado, no afecta saldos. */
public enum TransactionStatus {
    POSTED, PLANNED;

    /** Sin valor, el movimiento es POSTED. */
    public static TransactionStatus parseOrDefault(String value, String field) {
        if (value == null || value.isBlank()) {
            return POSTED;
        }
        return parseOptional(value, field);
    }

    public static TransactionStatus parseOptional(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "El estado debe ser POSTED o PLANNED");
        }
    }
}
