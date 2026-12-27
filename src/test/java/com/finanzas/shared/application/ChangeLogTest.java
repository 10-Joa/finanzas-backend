package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.PassThroughTransactionRunner;
import com.finanzas.identity.support.RecordingEventPublisher;
import com.finanzas.identity.support.TestClock;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.shared.application.RequestIdContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

public class ChangeLogTest {

    private static final UUID REQUEST = UUID.randomUUID();

    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final TestClock clock = new TestClock();
    private final WorkspaceAccess access = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()),
            WorkspaceRole.EDITOR);

    public record Thing(String name) {
    }

    @Test
    void anuncia_quien_que_y_en_que_peticion() {
        UUID id = UUID.randomUUID();
        new ChangeLog(events, new PassThroughTransactionRunner(), clock).updated(access, "thing", id, new Thing("a"), new Thing("b"))
                .contextWrite(ctx -> ctx.put(RequestIdContext.KEY, REQUEST.toString())).block();
        assertThat(events.published()).containsExactly(new EntityChangedEvent(access.workspaceId(), access.userId(), REQUEST, "thing", id,
                "UPDATE", Map.of("name", Map.of("before", "a", "after", "b")), clock.instant()));
    }

    public record Priced(String name, int price) {
    }

    @Test
    void al_editar_dice_de_cual_se_trata() {
        new ChangeLog(events, new PassThroughTransactionRunner(), clock)
                .updated(access, "thing", UUID.randomUUID(), new Priced("Luz", 1), new Priced("Luz", 2)).block();
        assertThat(((EntityChangedEvent) events.published().getFirst()).changes())
                .isEqualTo(Map.of("price", Map.of("before", 1, "after", 2), "name", Map.of("before", "Luz", "after", "Luz")));
    }

    @Test
    void si_no_cambio_nada_no_anuncia() {
        new ChangeLog(events, new PassThroughTransactionRunner(), clock)
                .updated(access, "thing", UUID.randomUUID(), new Thing("a"), new Thing("a")).block();
        assertThat(events.published()).isEmpty();
    }

    @Test
    void espera_a_que_se_confirme_la_transaccion() {
        List<Runnable> waiting = new ArrayList<>();
        TransactionRunner open = new PassThroughTransactionRunner() {
            @Override
            public Mono<Void> afterCommit(Runnable action) {
                return Mono.fromRunnable(() -> waiting.add(action));
            }
        };
        new ChangeLog(events, open, clock).created(access, "thing", UUID.randomUUID(), new Thing("a")).block();
        assertThat(events.published()).isEmpty();
        waiting.forEach(Runnable::run);
        assertThat(events.published()).hasSize(1);
    }

    @Test
    void un_fallo_al_anunciar_no_rompe_la_operacion() {
        events.failWhenPublishing();
        new ChangeLog(events, new PassThroughTransactionRunner(), clock).deleted(access, "thing", UUID.randomUUID(), new Thing("a")).block();
        assertThat(events.published()).isEmpty();
    }
}
