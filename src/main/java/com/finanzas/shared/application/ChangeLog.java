package com.finanzas.shared.application;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.domain.ChangeSet;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Con esto cada caso de uso anuncia lo que cambió, para el historial del espacio. El aviso ({@link EntityChangedEvent})
 * sale después de confirmar la transacción en curso: lo que se deshace no se anuncia. Si anunciarlo falla, queda en el log
 * y la operación termina bien.
 */
@Component
public class ChangeLog {

    public static final String CREATE = "CREATE";
    public static final String UPDATE = "UPDATE";
    public static final String DELETE = "DELETE";

    private static final Logger log = LoggerFactory.getLogger(ChangeLog.class);

    private final DomainEventPublisher events;
    private final TransactionRunner tx;
    private final Clock clock;

    public ChangeLog(DomainEventPublisher events, TransactionRunner tx, Clock clock) {
        this.events = events;
        this.tx = tx;
        this.clock = clock;
    }

    public Mono<Void> created(WorkspaceAccess access, String entity, UUID id, Record after) {
        return record(access.workspaceId(), access.userId(), entity, id, CREATE, ChangeSet.between(null, after));
    }

    /** Con lo que cambió y lo que dice de cuál se trata. Si no cambió nada, no se anuncia. */
    public Mono<Void> updated(WorkspaceAccess access, String entity, UUID id, Record before, Record after) {
        Map<String, Object> changes = ChangeSet.identified(before, after);
        return changes.isEmpty() ? Mono.empty()
                : record(access.workspaceId(), access.userId(), entity, id, UPDATE, changes);
    }

    public Mono<Void> deleted(WorkspaceAccess access, String entity, UUID id, Record before) {
        return record(access.workspaceId(), access.userId(), entity, id, DELETE, ChangeSet.between(before, null));
    }

    /** Para lo que no encaja en los anteriores. {@code changes} nunca debe llevar contraseñas, tokens ni enlaces. */
    public Mono<Void> record(WorkspaceId workspaceId, UserId userId, String entity, UUID id, String action,
                             Map<String, Object> changes) {
        return Mono.deferContextual(context -> {
            String requestId = context.getOrDefault(RequestIdContext.KEY, null);
            EntityChangedEvent event = new EntityChangedEvent(workspaceId, userId,
                    requestId == null ? null : UUID.fromString(requestId), entity, id, action, changes, clock.instant());
            return tx.afterCommit(() -> publish(event));
        });
    }

    private void publish(EntityChangedEvent event) {
        try {
            events.publish(event);
        } catch (RuntimeException e) {
            log.error("No se pudo anunciar un cambio workspace={} entidad={} id={} acción={}",
                    event.workspaceId().value(), event.entity(), event.entityId(), event.action(), e);
        }
    }
}
