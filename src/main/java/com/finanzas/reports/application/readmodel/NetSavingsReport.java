package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Ahorro neto de cada mes, su promedio y la tasa del periodo completo (null si no hubo ingresos). */
public record NetSavingsReport(List<PeriodTotals> months, BigDecimal average, BigDecimal savingsRate) {

    public static NetSavingsReport of(List<PeriodTotals> months, int scale) {
        PeriodTotals all = months.stream().reduce(PeriodTotals.empty(months.get(0).start()),
                (a, b) -> new PeriodTotals(a.start(), a.income().add(b.income()), a.expense().add(b.expense())));
        return new NetSavingsReport(List.copyOf(months),
                all.net().divide(BigDecimal.valueOf(months.size()), scale, RoundingMode.HALF_UP), MonthlyReport.savingsRate(all));
    }
}
