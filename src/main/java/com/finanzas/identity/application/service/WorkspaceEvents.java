package com.finanzas.identity.application.service;

import com.finanzas.identity.api.WorkspaceCreatedEvent;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Publica los eventos de espacios una vez confirmada la transacción. Un fallo del oyente no deshace lo ya creado. */
final class WorkspaceEvents {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceEvents.class);

    private WorkspaceEvents() {
    }

    static void created(DomainEventPublisher events, Clock clock, Workspace workspace, UserId owner) {
        try {
            events.publish(new WorkspaceCreatedEvent(workspace.id(), owner, workspace.name(),
                    workspace.baseCurrency().getCurrencyCode(), clock.instant()));
        } catch (RuntimeException e) {
            log.error("No se pudo procesar WorkspaceCreatedEvent workspace={}", workspace.id().value(), e);
        }
    }
}
