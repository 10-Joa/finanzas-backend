package com.finanzas.ledger.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Cuerpo de POST /transactions y PUT /transactions/{id}. Tipo y estado los valida el caso de uso (VALIDATION_ERROR con
 * el campo). El monto NO lleva @Positive a propósito: un monto cero o negativo responde 422 AMOUNT_MUST_BE_POSITIVE
 * (regla de negocio del catálogo), no 400. {@code version} solo cuenta al editar. @Digits acota los números a lo que cabe en la base y evita exponentes enormes.
 */
public record TransactionRequest(
        @NotNull LocalDate date,
        @NotBlank @Size(max = 10) String type,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull UUID accountId,
        @Size(max = 10) String status,
        UUID toAccountId,
        @Digits(integer = 12, fraction = 2) BigDecimal toAmount,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate,
        UUID categoryId,
        @Size(max = 500) String note,
        UUID projectId,
        UUID projectItemId,
        Integer version) {
}
