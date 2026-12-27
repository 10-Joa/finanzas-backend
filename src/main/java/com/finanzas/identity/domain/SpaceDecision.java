package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;

/**
 * Qué hacer con un espacio cuando su dueño elimina su cuenta. Pasa a {@code newOwner}, o a quien acepte {@code invitationId}; sin
 * ninguno de los dos se borra para todos.
 */
public record SpaceDecision(WorkspaceId workspaceId, UserId newOwner, UUID invitationId) {

    public SpaceDecision(WorkspaceId workspaceId, UserId newOwner) {
        this(workspaceId, newOwner, null);
    }

    /** Si llegara el día ahora, nadie se quedaría con él. */
    public boolean deletes() {
        return newOwner == null;
    }
}
