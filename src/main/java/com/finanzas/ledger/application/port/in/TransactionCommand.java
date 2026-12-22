package com.finanzas.ledger.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Datos de un movimiento al registrarlo o editarlo. {@code type} y {@code status} llegan como texto para que un valor
 * inválido responda VALIDATION_ERROR indicando el campo. {@code status} vacío = POSTED.
 */
public record TransactionCommand(String type, LocalDate date, BigDecimal amount, UUID accountId, String status,
                                 UUID toAccountId, BigDecimal toAmount, BigDecimal exchangeRate, UUID categoryId,
                                 String note, UUID projectId, UUID projectItemId) {
}
