package com.finanzas.identity.support;

import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.domain.DomainEvent;
import java.util.ArrayList;
import java.util.List;

/** Guarda los eventos publicados para poder revisarlos. Puede fallar a propósito para probar que no rompe la operación. */
public class RecordingEventPublisher implements DomainEventPublisher {

    private final List<DomainEvent> published = new ArrayList<>();
    private boolean failing;

    public List<DomainEvent> published() {
        return published;
    }

    public void failWhenPublishing() {
        failing = true;
    }

    @Override
    public void publish(DomainEvent event) {
        if (failing) {
            throw new IllegalStateException("el oyente falló");
        }
        published.add(event);
    }
}
