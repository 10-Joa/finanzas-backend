package com.finanzas.identity.api;

import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/** Lee los ajustes de un espacio sin conocer su dominio. */
public interface WorkspaceSettingsProvider {

    /** Los ajustes, o vacío si el espacio no existe o fue borrado. */
    Mono<WorkspaceSettings> find(WorkspaceId workspaceId);
}
