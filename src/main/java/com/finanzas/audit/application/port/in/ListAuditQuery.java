package com.finanzas.audit.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import reactor.core.publisher.Mono;

/** El historial del espacio, del más reciente al más antiguo. Solo el dueño. */
public interface ListAuditQuery {

    int DEFAULT_LIMIT = 50;
    int MAX_LIMIT = 200;

    /** {@code entity}, {@code cursor} y {@code limit} son opcionales. */
    Mono<AuditPage> list(WorkspaceAccess access, String entity, String cursor, Integer limit);
}
