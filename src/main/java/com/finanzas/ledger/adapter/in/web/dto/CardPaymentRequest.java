package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Cuerpo de POST /accounts/{id}/card-payments. Que los montos sean mayores que cero lo valida el dominio. */
public record CardPaymentRequest(
        @NotNull UUID fromAccountId,
        @NotNull LocalDate date,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @Digits(integer = 12, fraction = 2) BigDecimal extraAmount,
        @Digits(integer = 12, fraction = 2) BigDecimal extraCost,
        @Digits(integer = 12, fraction = 2) BigDecimal interest,
        UUID interestCategoryId,
        @Size(max = 500) String interestNote,
        @Size(max = 500) String note) {
}
