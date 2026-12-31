package com.finanzas.ledger.api;

import java.math.BigDecimal;
import java.util.UUID;

/** Lo que un movimiento programado toma de lo que lo programó (una regla recurrente). {@code amount}, en la moneda de la cuenta. */
public record ScheduledData(String type, BigDecimal amount, UUID accountId, UUID categoryId, String note) {
}
