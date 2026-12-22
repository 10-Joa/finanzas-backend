package com.finanzas.ledger.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Un movimiento que otro módulo pide registrar (pago de un proyecto, aporte a una meta, cuota de una tarjeta…).
 * Es el mismo movimiento que ven Semana, Resumen y Reportes: no se duplica dinero. {@code type}: INCOME, EXPENSE o
 * TRANSFER; {@code status}: POSTED (por defecto si es null) o PLANNED. Mismas reglas que {@code POST /transactions}.
 */
public record NewTransaction(String type, LocalDate date, BigDecimal amount, UUID accountId, UUID toAccountId,
                             BigDecimal toAmount, BigDecimal exchangeRate, UUID categoryId, String note, UUID projectId,
                             UUID projectItemId, String status) {
}
