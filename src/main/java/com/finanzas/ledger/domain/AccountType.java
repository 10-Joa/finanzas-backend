package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** Tipo de cuenta: solo una etiqueta que activa comportamiento. Solo la tarjeta de crédito admite límite, corte y pago. */
public enum AccountType {
    CASH, BANK, SAVINGS, CREDIT_CARD;

    public boolean isCreditCard() {
        return this == CREDIT_CARD;
    }

    /** Convierte el texto recibido (sin distinguir mayúsculas) o lanza un error de validación del campo. */
    public static AccountType parse(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, "El tipo de cuenta es obligatorio");
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "El tipo debe ser CASH, BANK, SAVINGS o CREDIT_CARD");
        }
    }
}
