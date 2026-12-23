package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Lo que se sabe que se pagará cada mes, en la moneda base. */
public record CommitmentsReport(List<Month> months) {

    public record Month(LocalDate start, BigDecimal installments, BigDecimal plannedPayments, BigDecimal recurring) {

        public BigDecimal total() {
            return installments.add(plannedPayments).add(recurring);
        }
    }
}
