package com.finanzas.ledger.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Un movimiento tal como lo ven otros módulos: los mismos datos que {@code GET /transactions/{id}}. */
public record RegisteredTransaction(UUID id, String type, String status, LocalDate date, BigDecimal amount, String currency,
                                    BigDecimal exchangeRate, BigDecimal amountBase, UUID accountId, UUID toAccountId,
                                    BigDecimal toAmount, UUID categoryId, String note, UUID projectId, UUID projectItemId,
                                    UUID createdBy, Instant createdAt, int version) {
}
