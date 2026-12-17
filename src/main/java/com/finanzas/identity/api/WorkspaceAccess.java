package com.finanzas.identity.api;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Objects;

/**
 * El espacio activo de la petición y el rol que la persona autenticada tiene en él. Lo deja el filtro de
 * {@code X-Workspace-Id} después de comprobar la membresía. Los módulos de negocio toman el {@code workspaceId} de aquí
 * y NUNCA de un parámetro del cliente.
 */
public record WorkspaceAccess(WorkspaceId workspaceId, UserId userId, WorkspaceRole role) {

    public WorkspaceAccess {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(role, "role");
    }

    public boolean can(WorkspaceRole minimum) {
        return role.allows(minimum);
    }
}
