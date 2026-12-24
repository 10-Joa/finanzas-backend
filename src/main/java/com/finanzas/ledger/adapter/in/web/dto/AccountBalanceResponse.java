package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.UUID;

/** {@code balanceBase} falta si no hay tipo de cambio; {@code debt} solo viene en tarjetas. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AccountBalanceResponse(UUID accountId, String name, String type, UUID customTypeId, String currency,
                                     BigDecimal balance, BigDecimal balanceBase, BigDecimal debt) {
}
