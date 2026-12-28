package com.finanzas.projects.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** El monto no lleva @Positive a propósito: cero o negativo responde 422 AMOUNT_MUST_BE_POSITIVE. */
public record ProjectPaymentRequest(
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull UUID accountId,
        LocalDate date,
        UUID projectItemId,
        @Size(max = 500) String note,
        @Size(max = 10) String status,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {
}
