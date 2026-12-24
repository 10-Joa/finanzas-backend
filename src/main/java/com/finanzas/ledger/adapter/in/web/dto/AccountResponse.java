package com.finanzas.ledger.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.UUID;

/** Los campos sin valor (enlace, y los de tarjeta en cuentas que no lo son) no aparecen. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AccountResponse(UUID id, String name, String type, UUID customTypeId, String currency,
                              BigDecimal openingBalance, boolean archived, String paymentUrl, Integer closingDay, Integer dueDay,
                              BigDecimal creditLimit) {
}
