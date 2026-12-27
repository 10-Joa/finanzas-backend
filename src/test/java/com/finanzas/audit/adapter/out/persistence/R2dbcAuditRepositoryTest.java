package com.finanzas.audit.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcAuditRepositoryTest {

    private static final DatabaseClient DB = PostgresDatabase.client();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        for (WorkspaceId w : List.of(ws, other)) {
            sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + w.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user.value() + "', '" + user.value() + "@correo.com', 'h', 'Ana')");
    }

    private final R2dbcAuditRepository repository = new R2dbcAuditRepository(DB, new JsonMapper());

    private EntityChangedEvent event(WorkspaceId w, UserId by, String entity, UUID request) {
        return new EntityChangedEvent(w, by, request, entity, UUID.randomUUID(), "UPDATE", Map.of("name", Map.of("before", "a", "after", "ñ")),
                Instant.parse("2026-12-07T15:00:00Z"));
    }

    @Test
    void guarda_y_lista_del_mas_reciente_al_mas_antiguo_solo_del_espacio() {
        EntityChangedEvent first = event(ws, user, "goal", UUID.randomUUID());
        EntityChangedEvent second = event(ws, null, "invitation", null);
        repository.append(first).block();
        repository.append(second).block();
        repository.append(event(other, user, "goal", null)).block();

        List<AuditEntry> all = repository.find(ws, null, null, 10).collectList().block();
        assertThat(all).extracting(AuditEntry::entityId).containsExactly(second.entityId(), first.entityId());
        assertThat(all.getLast()).usingRecursiveComparison().ignoringFields("id").isEqualTo(new AuditEntry(0, user, "Ana", "goal", first.entityId(),
                "UPDATE", first.changes(), first.occurredAt(), first.requestId()));
        assertThat(all.getFirst().userId()).isNull();
        assertThat(repository.find(ws, "goal", null, 10).collectList().block()).hasSize(1);
        assertThat(repository.find(ws, null, new AuditCursor(all.getFirst().id()), 10).collectList().block()).containsExactly(all.getLast());
        assertThat(repository.find(ws, null, null, 1).collectList().block()).containsExactly(all.getFirst());
    }

    @Test
    void al_eliminar_una_cuenta_solo_cambia_el_nombre_de_esa_persona() {
        UserId stranger = new UserId(UUID.randomUUID());
        for (UserId gone : List.of(user, stranger)) {
            repository.append(new EntityChangedEvent(ws, null, null, "member", gone.value(), "DELETE",
                    Map.of("name", Map.of("before", "Ana"), "role", Map.of("before", "EDITOR")), Instant.EPOCH)).block();
        }
        repository.append(new EntityChangedEvent(ws, null, null, "member", user.value(), "UPDATE", Map.of("role", Map.of("after", "EDITOR")),
                Instant.EPOCH)).block();
        repository.renameMember(user, "Usuario eliminado 1").block();
        assertThat(repository.find(ws, null, null, 10).collectList().block()).extracting(e -> e.changes().get("name"))
                .containsExactly(null, Map.of("before", "Ana"), Map.of("before", "Usuario eliminado 1"));
    }
}
