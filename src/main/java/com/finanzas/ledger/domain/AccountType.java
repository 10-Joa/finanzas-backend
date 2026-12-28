package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/**
 * Tipo de cuenta. Solo la tarjeta de crédito se comporta distinto (deuda, límite, corte y pago); los demás son dinero que
 * se tiene y su tipo es una etiqueta. {@code CUSTOM}: uno creado en el espacio, ver {@link CustomAccountType}.
 */
public enum AccountType {
    CASH("Efectivo", "Cash"), SAVINGS("Cuenta de ahorro", "Savings account"), CREDIT_CARD("Tarjeta de crédito", "Credit card"), CUSTOM(null, null);

    private final String spanish;
    private final String english;

    AccountType(String spanish, String english) {
        this.spanish = spanish;
        this.english = english;
    }

    /** Cómo se llama para las personas; null en {@code CUSTOM}, que lleva el nombre de su tipo propio. */
    public String label(Language language) {
        return language.pick(spanish, english);
    }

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
            throw new ValidationException(field, "El tipo debe ser CASH, SAVINGS, CREDIT_CARD o CUSTOM");
        }
    }
}
