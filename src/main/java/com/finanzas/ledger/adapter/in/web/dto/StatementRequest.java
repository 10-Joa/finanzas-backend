package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Cuerpo de PUT /accounts/{id}/statements/{period}. */
public record StatementRequest(
        @NotNull LocalDate closingDate,
        @NotNull LocalDate dueDate,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal statementAmount,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal minimumPayment,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal extraAmount,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal totalAmount) {
}
