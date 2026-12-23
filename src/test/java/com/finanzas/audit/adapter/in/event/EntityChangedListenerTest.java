package com.finanzas.audit.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import com.finanzas.shared.domain.EntityChangedEvent;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

class EntityChangedListenerTest {

    private static final EntityChangedEvent EVENT = new EntityChangedEvent(new WorkspaceId(UUID.randomUUID()), new UserId(UUID.randomUUID()), null,
            "goal", UUID.randomUUID(), "CREATE", Map.of(), Instant.EPOCH);

    @Test
    void reintenta_y_no_deja_escapar_el_error() {
        AtomicInteger calls = new AtomicInteger();
        new EntityChangedListener(event -> calls.incrementAndGet() < 3 ? Mono.error(new IllegalStateException("sin conexión")) : Mono.empty(),
                Retry.max(3)).on(EVENT);
        assertThat(calls).hasValue(3);

        calls.set(0);
        new EntityChangedListener(event -> {
            calls.incrementAndGet();
            throw new IllegalStateException("siempre");
        }, Retry.max(2)).on(EVENT);
        assertThat(calls).hasValue(3);
    }
}
