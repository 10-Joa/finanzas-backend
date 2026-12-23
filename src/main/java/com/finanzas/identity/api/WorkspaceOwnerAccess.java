package com.finanzas.identity.api;

import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/**
 * El acceso del dueño de un espacio, para lo que ocurre sin una persona conectada (tareas programadas): lo que registran
 * queda a nombre del dueño. NUNCA usarlo para atender una petición: ahí el acceso sale de {@code X-Workspace-Id}.
 */
public interface WorkspaceOwnerAccess {

    /** El acceso del dueño, o vacío si el espacio no existe o fue borrado. */
    Mono<WorkspaceAccess> ownerOf(WorkspaceId workspaceId);
}
