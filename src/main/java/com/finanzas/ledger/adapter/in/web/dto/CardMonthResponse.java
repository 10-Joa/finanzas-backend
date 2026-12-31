package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Los montos del estado de cuenta faltan si no se anotaron; {@code dueDate}, si la tarjeta no tiene día de pago. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CardMonthResponse(String period, LocalDate closingDate, LocalDate dueDate, BigDecimal spent, BigDecimal extraSpent,
                                BigDecimal paid, BigDecimal extraPaid, BigDecimal statementAmount, BigDecimal extraAmount,
                                BigDecimal totalAmount) {
}
