package com.finanzas.bootstrap;

import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.EventMetadata;
import com.finanzas.shared.domain.DomainEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Adaptador: publica los eventos de dominio con el mecanismo de eventos de Spring. */
@Component
class SpringDomainEventPublisher implements DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(SpringDomainEventPublisher.class);

    private final ApplicationEventPublisher publisher;

    SpringDomainEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    /**
     * Los oyentes corren de forma síncrona en este mismo hilo, donde el MDC ya trae requestId, userId y workspaceId
     * (ver {@link EventMetadata}); aquí se dejan en el log para poder seguir un evento hasta su petición.
     */
    @Override
    public void publish(DomainEvent event) {
        if (log.isDebugEnabled()) {
            EventMetadata meta = EventMetadata.current();
            log.debug("Evento publicado tipo={} requestId={} userId={} workspaceId={}",
                    event.getClass().getSimpleName(), meta.requestId(), meta.userId(), meta.workspaceId());
        }
        publisher.publishEvent(event);
    }
}
