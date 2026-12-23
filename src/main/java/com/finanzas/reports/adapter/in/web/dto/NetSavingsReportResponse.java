package com.finanzas.reports.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/** {@code savingsRate} falta si no hubo ingresos en todo el periodo. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NetSavingsReportResponse(List<Month> months, BigDecimal average, BigDecimal savingsRate) {

    public record Month(String month, BigDecimal net) {
    }
}
