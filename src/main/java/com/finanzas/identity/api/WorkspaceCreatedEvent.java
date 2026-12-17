package com.finanzas.identity.api;

import com.finanzas.shared.domain.DomainEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;

/**
 * Se publica DESPUÉS de confirmar la transacción que crea un espacio (el registro y {@code POST /workspaces}).
 * Otros módulos reaccionan sin que identity los conozca; por ejemplo, ledger crea las categorías iniciales (paso 3).
 * Como ya se confirmó, el espacio y su dueño existen en la base cuando el oyente actúa.
 */
public record WorkspaceCreatedEvent(WorkspaceId workspaceId, UserId ownerId, String name, String baseCurrency,
                                    Instant occurredAt) implements DomainEvent {
}
