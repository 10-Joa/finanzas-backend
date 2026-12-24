package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Cuerpo de POST /accounts y PUT /accounts/{id}. El tipo y la moneda los valida el caso de uso (VALIDATION_ERROR con el
 * campo). @Digits acota los montos a lo que cabe en la base (12 enteros y 2 decimales) y evita números con exponentes
 * enormes que cuesta redondear.
 */
public record AccountRequest(
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 20) String type,
        UUID customTypeId,
        @NotBlank @Size(max = 3) String currency,
        @Digits(integer = 12, fraction = 2) BigDecimal openingBalance,
        @Size(max = 500) String paymentUrl,
        @Min(1) @Max(31) Integer closingDay,
        @Min(1) @Max(31) Integer dueDay,
        @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal creditLimit) {
}
