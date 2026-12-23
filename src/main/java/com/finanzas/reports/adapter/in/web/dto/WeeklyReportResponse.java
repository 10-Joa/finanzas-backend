package com.finanzas.reports.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record WeeklyReportResponse(List<Week> weeks, List<Day> days) {

    public record Week(LocalDate weekStart, BigDecimal income, BigDecimal expense, BigDecimal net) {
    }

    public record Day(LocalDate date, List<ReportTransactionResponse> transactions) {
    }
}
