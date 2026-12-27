package com.finanzas.audit.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.audit.application.port.in.AuditPage;
import com.finanzas.audit.application.port.out.AuditRepository;
import com.finanzas.audit.domain.AuditCursor;
import com.finanzas.audit.domain.AuditEntry;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class AuditServiceTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceAccess owner = new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.OWNER);
    private final List<AuditEntry> stored = new ArrayList<>();
    private final AuditService service = new AuditService(new AuditRepository() {
        @Override
        public Mono<Void> append(EntityChangedEvent e) {
            return Mono.fromRunnable(() -> stored.addFirst(new AuditEntry(stored.size() + 1L, e.userId(), "Ana", e.entity(), e.entityId(), e.action(),
                    e.changes(), e.occurredAt(), e.requestId())));
        }

        @Override
        public Mono<Void> renameMember(UserId userId, String newName) {
            return Mono.empty();
        }

        @Override
        public Flux<AuditEntry> find(WorkspaceId w, String entity, AuditCursor before, int limit) {
            return Flux.fromIterable(stored).filter(e -> w.equals(ws) && (entity == null || e.entity().equals(entity))
                    && (before == null || e.id() < before.id())).take(limit);
        }
    });

    private void store(int count) {
        for (int i = 0; i < count; i++) {
            service.record(new EntityChangedEvent(ws, owner.userId(), null, i % 2 == 0 ? "goal" : "account", UUID.randomUUID(), "CREATE", Map.of(),
                    Instant.EPOCH)).block();
        }
    }

    @Test
    void pagina_del_mas_reciente_al_mas_antiguo_sin_repetir() {
        store(5);
        AuditPage first = service.list(owner, null, null, 2).block();
        AuditPage second = service.list(owner, null, first.nextCursor(), 2).block();
        AuditPage last = service.list(owner, null, second.nextCursor(), 2).block();
        assertThat(List.of(first, second, last)).flatExtracting(AuditPage::items).extracting(AuditEntry::id).containsExactly(5L, 4L, 3L, 2L, 1L);
        assertThat(last.nextCursor()).isNull();
        assertThat(service.list(owner, null, null, 5).block().nextCursor()).isNull();
    }

    @Test
    void filtra_por_entidad_y_por_defecto_trae_50() {
        store(120);
        assertThat(service.list(owner, " goal ", null, null).block().items()).hasSize(50).allMatch(e -> e.entity().equals("goal"));
        assertThat(service.list(owner, "", null, 200).block().items()).hasSize(120);
    }

    @Test
    void solo_el_dueno_y_con_parametros_validos() {
        WorkspaceAccess editor = new WorkspaceAccess(ws, owner.userId(), WorkspaceRole.EDITOR);
        Expect.thrown(ForbiddenException.class, () -> service.list(editor, null, null, null).block());
        for (int limit : new int[] {0, 201, -1}) {
            assertThat(Expect.thrown(ValidationException.class, () -> service.list(owner, null, null, limit).block()).field()).isEqualTo("limit");
        }
        for (String cursor : new String[] {"***", "YTF8", "djF8MQ", "a"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> service.list(owner, null, cursor, null).block()).field()).isEqualTo("cursor");
        }
    }
}
