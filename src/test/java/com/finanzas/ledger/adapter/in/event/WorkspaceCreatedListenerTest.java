package com.finanzas.ledger.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.finanzas.identity.api.WorkspaceCreatedEvent;
import com.finanzas.ledger.application.port.in.SeedDefaultCategoriesUseCase;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class WorkspaceCreatedListenerTest {

    private final List<WorkspaceId> seeded = new ArrayList<>();

    private WorkspaceCreatedEvent event(WorkspaceId ws) {
        return new WorkspaceCreatedEvent(ws, new UserId(UUID.randomUUID()), "Hogar", "PEN", Instant.parse("2026-12-07T15:00:00Z"));
    }

    @Test
    void al_crearse_un_espacio_siembra_sus_categorias_iniciales() {
        WorkspaceCreatedListener listener = new WorkspaceCreatedListener(new SeedDefaultCategoriesUseCase() {
            @Override
            public Mono<Boolean> seedFor(WorkspaceId workspaceId) {
                return Mono.fromSupplier(() -> {
                    seeded.add(workspaceId);
                    return true;
                });
            }

            @Override
            public Mono<Integer> seedAllMissing() {
                return Mono.just(0);
            }
        });
        WorkspaceId ws = new WorkspaceId(UUID.randomUUID());

        listener.on(event(ws));

        assertThat(seeded).containsExactly(ws);
    }

    @Test
    void si_la_siembra_falla_el_error_no_sube_a_quien_publico_el_evento() {
        WorkspaceCreatedListener listener = new WorkspaceCreatedListener(new SeedDefaultCategoriesUseCase() {
            @Override
            public Mono<Boolean> seedFor(WorkspaceId workspaceId) {
                return Mono.error(new IllegalStateException("base caída"));
            }

            @Override
            public Mono<Integer> seedAllMissing() {
                return Mono.just(0);
            }
        });

        assertThatCode(() -> listener.on(event(new WorkspaceId(UUID.randomUUID())))).doesNotThrowAnyException();
    }
}
