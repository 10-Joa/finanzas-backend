package com.finanzas.projects.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.ledger.api.RegisteredTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** El movimiento de un pago, con la misma forma que en {@code /transactions}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectTransactionResponse(UUID id, LocalDate date, String type, String status, BigDecimal amount,
                                         String currency, UUID accountId, BigDecimal exchangeRate, BigDecimal amountBase,
                                         UUID categoryId, String note, UUID projectId, UUID projectItemId, UUID createdBy,
                                         Instant createdAt, int version) {

    public static ProjectTransactionResponse of(RegisteredTransaction t) {
        return new ProjectTransactionResponse(t.id(), t.date(), t.type(), t.status(), t.amount(), t.currency(), t.accountId(),
                t.exchangeRate(), t.amountBase(), t.categoryId(), t.note(), t.projectId(), t.projectItemId(), t.createdBy(),
                t.createdAt(), t.version());
    }
}
