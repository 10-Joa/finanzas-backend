package com.finanzas.shared.application;

import com.finanzas.shared.domain.DomainEvent;

/** Puerto de salida para publicar eventos de dominio. Lo implementa un adaptador en bootstrap. */
public interface DomainEventPublisher {

    void publish(DomainEvent event);
}
