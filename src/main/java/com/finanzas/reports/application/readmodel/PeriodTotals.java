package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ingresos y egresos de una semana o un mes en la moneda base. {@code start} es el primer día del periodo. */
public record PeriodTotals(LocalDate start, BigDecimal income, BigDecimal expense) {

    public static PeriodTotals empty(LocalDate start) {
        return new PeriodTotals(start, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public BigDecimal net() {
        return income.subtract(expense);
    }
}
