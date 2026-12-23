package com.finanzas.shared.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Algo del espacio se creó, cambió o se borró. Cada módulo lo publica por medio de {@code ChangeLog}; el módulo de
 * auditoría lo guarda.
 *
 * @param userId    quién lo hizo; null si no tenía sesión (rechazar una invitación con su enlace)
 * @param requestId la petición (o la ejecución de la tarea programada) que lo hizo; puede ser null
 * @param entity    qué cambió: transaction, account, project…
 * @param action    CREATE, UPDATE, DELETE, CONFIRM, RESTORE, PAY…
 * @param changes   por cada campo, {@code before} y {@code after} (ver {@link ChangeSet})
 */
public record EntityChangedEvent(WorkspaceId workspaceId, UserId userId, UUID requestId, String entity, UUID entityId,
                                 String action, Map<String, Object> changes, Instant occurredAt) implements DomainEvent {
}
