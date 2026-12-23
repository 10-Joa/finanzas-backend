package com.finanzas.audit.application.port.out;

import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** El historial solo crece: no hay forma de cambiar ni borrar una entrada. */
public interface AuditRepository {

    Mono<Void> append(EntityChangedEvent event);

    /** Las anteriores a {@code before} (null = desde la última), de la más reciente a la más antigua. */
    Flux<AuditEntry> find(WorkspaceId workspaceId, String entity, AuditCursor before, int limit);
}
