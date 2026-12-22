package com.finanzas.ledger.api;

import com.finanzas.shared.domain.DomainEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Se publica DESPUÉS de confirmar la transacción de base de datos cuando un movimiento pasa a contar de verdad
 * (POSTED): al registrarlo ya confirmado, al confirmar uno pendiente o al editar uno pendiente dejándolo confirmado.
 * Otros módulos reaccionan sin que ledger los conozca: auditoría, avance de metas, etc. Quién y desde qué petición
 * (requestId, userId, workspaceId) se lee con {@code EventMetadata.current()} en el oyente.
 *
 * @param type INCOME, EXPENSE o TRANSFER
 */
public record TransactionPostedEvent(WorkspaceId workspaceId, UUID transactionId, String type, LocalDate date,
                                     BigDecimal amount, String currency, UUID accountId, UUID toAccountId,
                                     UUID categoryId, UserId createdBy, Instant occurredAt) implements DomainEvent {
}
