package com.finanzas.reports.application.readmodel;

import java.time.LocalDate;
import java.util.List;

/** Las semanas completas que tocan un mes, con sus totales, y todos sus días (también los que no tienen movimientos). */
public record WeeklyReport(List<PeriodTotals> weeks, List<Day> days) {

    public record Day(LocalDate date, List<ReportTransaction> transactions) {
    }
}
