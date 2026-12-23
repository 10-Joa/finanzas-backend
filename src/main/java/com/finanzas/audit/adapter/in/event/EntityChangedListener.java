package com.finanzas.audit.adapter.in.event;

import org.springframework.beans.factory.annotation.Autowired;
import com.finanzas.audit.application.port.in.RecordAuditEntryUseCase;
import com.finanzas.shared.domain.EntityChangedEvent;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Adaptador de entrada por eventos: guarda en el historial lo que anuncian los demás módulos. El cambio ya está confirmado
 * en la base de datos y esto corre aparte: no hace esperar a quien lo hizo y, si falla, se reintenta y al final queda en
 * el log, pero el cambio no se pierde.
 */
@Component
class EntityChangedListener {

    private static final Logger log = LoggerFactory.getLogger(EntityChangedListener.class);

    private final RecordAuditEntryUseCase audit;
    private final Retry retry;

    @Autowired
    EntityChangedListener(RecordAuditEntryUseCase audit) {
        this(audit, Retry.backoff(3, Duration.ofMillis(200)));
    }

    EntityChangedListener(RecordAuditEntryUseCase audit, Retry retry) {
        this.audit = audit;
        this.retry = retry;
    }

    @EventListener
    public void on(EntityChangedEvent event) {
        Mono.defer(() -> audit.record(event)).retryWhen(retry).subscribe(
                done -> { },
                error -> log.error("No se guardó en el historial workspace={} entidad={} id={} acción={} requestId={}",
                        event.workspaceId().value(), event.entity(), event.entityId(), event.action(), event.requestId(), error));
    }
}
