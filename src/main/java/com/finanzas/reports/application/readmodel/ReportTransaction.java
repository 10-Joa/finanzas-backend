package com.finanzas.reports.application.readmodel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Un movimiento tal como se muestra en un reporte (los mismos datos que {@code GET /transactions}). */
public record ReportTransaction(UUID id, LocalDate date, String type, String status, BigDecimal amount, String currency,
                                UUID accountId, UUID toAccountId, BigDecimal toAmount, BigDecimal exchangeRate,
                                BigDecimal amountBase, UUID categoryId, String note, UUID projectId, UUID projectItemId,
                                UUID createdBy, Instant createdAt, int version) {
}
