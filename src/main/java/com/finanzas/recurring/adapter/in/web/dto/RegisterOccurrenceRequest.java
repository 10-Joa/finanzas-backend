package com.finanzas.recurring.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Cuerpo de POST /recurring-rules/{ruleId}/register. Que el monto sea mayor que cero y la fecha, lo valida ledger. */
public record RegisterOccurrenceRequest(
        @NotNull LocalDate dueDate,
        LocalDate date,
        @Digits(integer = 12, fraction = 2) BigDecimal amount,
        UUID accountId,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {
}
