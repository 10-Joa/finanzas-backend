package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/** INCOME (ingreso), EXPENSE (egreso) o TRANSFER (entre cuentas propias: no es ingreso ni gasto). */
public enum TransactionType {
    INCOME, EXPENSE, TRANSFER;

    public boolean isTransfer() {
        return this == TRANSFER;
    }

    /** El tipo de categoría que le corresponde (solo ingresos y egresos). */
    public CategoryKind categoryKind() {
        return switch (this) {
            case INCOME -> CategoryKind.INCOME;
            case EXPENSE -> CategoryKind.EXPENSE;
            case TRANSFER -> throw new IllegalStateException("Las transferencias no llevan categoría");
        };
    }

    public static TransactionType parse(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, "El tipo de movimiento es obligatorio (INCOME, EXPENSE o TRANSFER)");
        }
        return parseOptional(value, field);
    }

    public static TransactionType parseOptional(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "El tipo debe ser INCOME, EXPENSE o TRANSFER");
        }
    }
}
