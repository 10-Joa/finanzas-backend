package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Suma de los compromisos de un tipo en un mes. {@code currency} es la de {@code amount}; null si ya está en la moneda base. */
public record CommitmentTotal(LocalDate month, Kind kind, String currency, BigDecimal amount) {

    public enum Kind { INSTALLMENT, PLANNED, RECURRING }
}
