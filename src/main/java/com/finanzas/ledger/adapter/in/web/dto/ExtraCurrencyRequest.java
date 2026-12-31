package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Cuerpo de PUT /accounts/{id}/extra-currency. */
public record ExtraCurrencyRequest(
        @NotBlank @Size(max = 3) String currency,
        @Digits(integer = 12, fraction = 2) BigDecimal openingBalance) {
}
