package com.finanzas.installments.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/** Cuerpo para marcar una cuota como pagada o pendiente. */
public record MarkInstallmentRequest(
        @NotNull Boolean paid,
        @Digits(integer = 12, fraction = 2) BigDecimal actualAmount,
        UUID paymentTransactionId) {
}
