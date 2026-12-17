package com.finanzas.identity.api;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/** Averigua si una persona pertenece a un espacio y con qué rol. Lo usa el filtro de {@code X-Workspace-Id}. */
public interface WorkspaceAccessResolver {

    /** El acceso de la persona al espacio, o vacío si no es miembro. */
    Mono<WorkspaceAccess> resolve(UserId userId, WorkspaceId workspaceId);
}
