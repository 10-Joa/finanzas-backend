package com.finanzas.audit.adapter.out.persistence;

import com.finanzas.audit.application.port.out.AuditRepository;
import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Adaptador de salida: historial en PostgreSQL (tabla audit_log). */
@Repository
class R2dbcAuditRepository implements AuditRepository {

    private static final TypeReference<LinkedHashMap<String, Object>> CHANGES = new TypeReference<>() {
    };

    private final DatabaseClient db;
    private final JsonMapper json;

    R2dbcAuditRepository(DatabaseClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Override
    public Mono<Void> append(EntityChangedEvent e) {
        DatabaseClient.GenericExecuteSpec spec = db.sql("INSERT INTO audit_log (workspace_id, user_id, entity, entity_id, action, changes, "
                        + "request_id, at) VALUES (:ws, :user, :entity, :id, :action, CAST(:changes AS jsonb), :request, :at)")
                .bind("ws", e.workspaceId().value())
                .bind("entity", e.entity())
                .bind("id", e.entityId())
                .bind("action", e.action())
                .bind("changes", json.writeValueAsString(e.changes()))
                .bind("at", e.occurredAt().atOffset(ZoneOffset.UTC));
        spec = e.userId() == null ? spec.bindNull("user", UUID.class) : spec.bind("user", e.userId().value());
        spec = e.requestId() == null ? spec.bindNull("request", UUID.class) : spec.bind("request", e.requestId());
        return spec.fetch().rowsUpdated().then();
    }

    @Override
    public Flux<AuditEntry> find(WorkspaceId workspaceId, String entity, AuditCursor before, int limit) {
        DatabaseClient.GenericExecuteSpec spec = db.sql("SELECT id, user_id, entity, entity_id, action, changes::text AS changes, at, request_id "
                        + "FROM audit_log WHERE workspace_id = :ws" + (entity == null ? "" : " AND entity = :entity")
                        + (before == null ? "" : " AND id < :before") + " ORDER BY id DESC LIMIT :limit")
                .bind("ws", workspaceId.value())
                .bind("limit", limit);
        if (entity != null) {
            spec = spec.bind("entity", entity);
        }
        if (before != null) {
            spec = spec.bind("before", before.id());
        }
        return spec.map(this::toEntry).all();
    }

    private AuditEntry toEntry(Readable row) {
        UUID user = row.get("user_id", UUID.class);
        String changes = row.get("changes", String.class);
        return new AuditEntry(row.get("id", Long.class), user == null ? null : new UserId(user), row.get("entity", String.class),
                row.get("entity_id", UUID.class), row.get("action", String.class),
                changes == null ? Map.of() : json.readValue(changes, CHANGES),
                row.get("at", OffsetDateTime.class).toInstant(), row.get("request_id", UUID.class));
    }
}
