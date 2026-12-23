package com.finanzas.savings.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Un monto negativo es un retiro; cero responde 422 AMOUNT_MUST_BE_POSITIVE. */
public record ContributionRequest(
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        LocalDate date,
        @Size(max = 500) String note,
        UUID fromAccountId,
        UUID toAccountId,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {
}
