package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Cuerpo de POST /exchange-rates. Las monedas las valida el caso de uso; el valor (> 0) lo valida el dominio. */
public record ExchangeRateRequest(
        @NotBlank @Size(max = 3) String fromCurrency,
        @NotBlank @Size(max = 3) String toCurrency,
        @NotNull LocalDate date,
        @NotNull @Digits(integer = 10, fraction = 8) BigDecimal rate) {
}
