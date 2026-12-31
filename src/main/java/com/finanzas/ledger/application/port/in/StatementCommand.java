package com.finanzas.ledger.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Fechas reales (y montos opcionales, ver {@code CardStatement}) del estado de cuenta de un mes. */
public record StatementCommand(LocalDate closingDate, LocalDate dueDate, BigDecimal statementAmount,
                               BigDecimal minimumPayment, BigDecimal extraAmount, BigDecimal totalAmount) {
}
