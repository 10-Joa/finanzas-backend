package com.finanzas.installments.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Cuerpo del pago de una cuota. */
public record PayInstallmentRequest(
        @NotNull UUID fromAccountId,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal actualAmount,
        LocalDate date,
        @Size(max = 500) String note,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {
}
