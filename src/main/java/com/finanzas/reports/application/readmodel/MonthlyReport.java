package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Una fila por cada mes del rango (también los que no tienen movimientos) y el promedio mensual. */
public record MonthlyReport(List<PeriodTotals> months, BigDecimal averageIncome, BigDecimal averageExpense) {

    private static final int RATE_SCALE = 4;

    /** {@code scale}: decimales de la moneda base, a los que se redondean los promedios. */
    public static MonthlyReport of(List<PeriodTotals> months, int scale) {
        BigDecimal count = BigDecimal.valueOf(months.size());
        BigDecimal income = months.stream().map(PeriodTotals::income).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expense = months.stream().map(PeriodTotals::expense).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new MonthlyReport(List.copyOf(months), income.divide(count, scale, RoundingMode.HALF_UP),
                expense.divide(count, scale, RoundingMode.HALF_UP));
    }

    /** Tasa de ahorro = neto ÷ ingresos (0.136 = 13.6 %); null si no hubo ingresos. */
    public static BigDecimal savingsRate(PeriodTotals month) {
        return month.income().signum() == 0 ? null
                : month.net().divide(month.income(), RATE_SCALE, RoundingMode.HALF_UP);
    }
}
