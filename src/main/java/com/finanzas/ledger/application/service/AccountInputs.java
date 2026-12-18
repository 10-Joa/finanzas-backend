package com.finanzas.ledger.application.service;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Locale;

/** Convierte lo que llega de la API en tipos del dominio. */
final class AccountInputs {

    private AccountInputs() {
    }

    /** Moneda ISO 4217 obligatoria, con decimales definidos (así se descartan códigos como XXX). */
    static Currency currency(String code) {
        if (code == null || code.isBlank()) {
            throw new ValidationException("currency", "La moneda es obligatoria");
        }
        try {
            Currency currency = Currency.getInstance(code.strip().toUpperCase(Locale.ROOT));
            if (currency.getDefaultFractionDigits() < 0) {
                throw new IllegalArgumentException("sin decimales");
            }
            return currency;
        } catch (IllegalArgumentException e) {
            throw new ValidationException("currency", "La moneda no es válida (use un código ISO 4217 como PEN o USD)");
        }
    }

    static Money money(BigDecimal amount, Currency currency) {
        return amount == null ? null : new Money(amount, currency);
    }
}
