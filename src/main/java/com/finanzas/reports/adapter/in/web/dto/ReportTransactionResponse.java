package com.finanzas.reports.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Esquema {@code Transaction} del contrato. Los campos sin valor no aparecen. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReportTransactionResponse(UUID id, LocalDate date, String type, String status, BigDecimal amount, String currency,
                                        UUID accountId, UUID toAccountId, BigDecimal toAmount, BigDecimal exchangeRate,
                                        BigDecimal amountBase, UUID categoryId, String note, UUID projectId,
                                        UUID projectItemId, UUID createdBy, Instant createdAt, int version) {
}
