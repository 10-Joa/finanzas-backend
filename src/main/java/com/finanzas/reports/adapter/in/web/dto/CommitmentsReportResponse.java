package com.finanzas.reports.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.List;

public record CommitmentsReportResponse(List<Month> months) {

    public record Month(String month, BigDecimal installments, BigDecimal plannedPayments, BigDecimal recurring, BigDecimal total) {
    }
}
