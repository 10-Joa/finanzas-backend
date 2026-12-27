package com.finanzas.audit.application.port.out;

import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** El historial solo crece. Lo único que cambia en una entrada es el nombre de quien eliminó su cuenta. */
public interface AuditRepository {

    Mono<Void> append(EntityChangedEvent event);

    /** El nombre de un miembro que salió se guardó en su entrada: se sustituye por este. */
    Mono<Void> renameMember(UserId userId, String newName);

    /** Las anteriores a {@code before} (null = desde la última), de la más reciente a la más antigua. */
    Flux<AuditEntry> find(WorkspaceId workspaceId, String entity, AuditCursor before, int limit);
}
