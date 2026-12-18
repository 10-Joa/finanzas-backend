package com.finanzas.ledger.adapter.in.event;

import com.finanzas.identity.api.WorkspaceCreatedEvent;
import com.finanzas.ledger.application.port.in.SeedDefaultCategoriesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Adaptador de entrada por eventos: cuando identity crea un espacio (ya confirmado en la base), ledger le siembra las
 * categorías iniciales. Corre fuera de la petición HTTP: no hace esperar a quien se registró y un fallo no la rompe
 * (queda en el log; la lista de categorías y el arranque lo reintentan, y la siembra es idempotente).
 */
@Component
class WorkspaceCreatedListener {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceCreatedListener.class);

    private final SeedDefaultCategoriesUseCase seed;

    WorkspaceCreatedListener(SeedDefaultCategoriesUseCase seed) {
        this.seed = seed;
    }

    @EventListener
    public void on(WorkspaceCreatedEvent event) {
        seed.seedFor(event.workspaceId()).subscribe(
                created -> { },
                error -> log.error("No se pudieron crear las categorías iniciales workspace={}",
                        event.workspaceId().value(), error));
    }
}
