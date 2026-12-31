package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CardStatementResponse(String period, LocalDate closingDate, LocalDate dueDate, BigDecimal statementAmount,
                                    BigDecimal minimumPayment, Instant paidAt, BigDecimal extraAmount, BigDecimal totalAmount) {
}
