package com.finanzas.budgets.domain;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Currency;
import java.util.UUID;

/** Límite de gasto de una categoría en un mes, en la moneda base del espacio. Hay uno por categoría y mes. Cero vale: «este mes, nada». */
public record Budget(UUID id, WorkspaceId workspaceId, UUID categoryId, YearMonth month, BigDecimal limitAmount) {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    public static Budget create(WorkspaceId workspaceId, UUID categoryId, YearMonth month, BigDecimal limitAmount, Currency base) {
        return new Budget(UUID.randomUUID(), workspaceId, categoryId, month, limit(limitAmount, base));
    }

    public Budget withLimit(BigDecimal newLimit, Currency base) {
        return new Budget(id, workspaceId, categoryId, month, limit(newLimit, base));
    }

    /** {@code YYYY-MM}. */
    public static YearMonth parseMonth(String text) {
        if (text == null || !text.matches("[0-9]{4}-(0[1-9]|1[0-2])")) {
            throw new ValidationException("month", "Indica el mes como AAAA-MM, por ejemplo 2026-12");
        }
        return YearMonth.parse(text);
    }

    private static BigDecimal limit(BigDecimal amount, Currency base) {
        if (amount == null) {
            throw new ValidationException("limitAmount", "El límite es obligatorio");
        }
        if (amount.signum() < 0) {
            throw new ValidationException("limitAmount", "El límite no puede ser negativo");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {   // antes de redondear: redondear 1E100000000 agota la memoria
            throw new ValidationException("limitAmount", "El límite es demasiado grande");
        }
        return new Money(amount, base).amount();
    }
}
