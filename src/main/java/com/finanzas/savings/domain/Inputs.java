package com.finanzas.savings.domain;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.Currency;

/** Limpieza y límites comunes a metas, lugares, rubros y aportes. */
final class Inputs {

    static final int MAX_NAME = 120;
    static final int MAX_NOTE = 500;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    private Inputs() {
    }

    static String name(String value) {
        String clean = text("name", value, MAX_NAME);
        if (clean == null) {
            throw new ValidationException("name", "El nombre es obligatorio");
        }
        return clean;
    }

    static String text(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip();
        if (clean.length() > max) {
            throw new ValidationException(field, "Admite hasta " + max + " caracteres");
        }
        return clean;
    }

    /** Monto opcional mayor que cero. */
    static BigDecimal positive(String field, BigDecimal value, Currency currency) {
        BigDecimal clean = notNegative(field, value, currency);
        if (clean != null && clean.signum() == 0) {
            throw new ValidationException(field, "Debe ser mayor que cero; déjalo vacío si aún no lo sabes");
        }
        return clean;
    }

    static BigDecimal notNegative(String field, BigDecimal value, Currency currency) {
        if (value == null) {
            return null;
        }
        BigDecimal clean = new Money(value, currency).amount();
        if (value.signum() < 0 || clean.compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException(field, "El monto debe estar entre 0 y " + MAX_AMOUNT.toPlainString());
        }
        return clean;
    }
}
