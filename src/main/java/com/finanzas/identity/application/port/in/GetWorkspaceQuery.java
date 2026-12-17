package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/** Detalle de un espacio. Exige ser miembro (rol mínimo VIEWER). */
public interface GetWorkspaceQuery {

    Mono<WorkspaceView> get(UserId userId, WorkspaceId workspaceId);
}
