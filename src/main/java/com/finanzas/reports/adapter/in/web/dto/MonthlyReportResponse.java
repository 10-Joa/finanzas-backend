package com.finanzas.reports.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

public record MonthlyReportResponse(List<Month> months, BigDecimal averageIncome, BigDecimal averageExpense) {

    /** {@code savingsRate} falta si el mes no tuvo ingresos. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Month(String month, BigDecimal income, BigDecimal expense, BigDecimal net, BigDecimal savingsRate) {
    }
}
