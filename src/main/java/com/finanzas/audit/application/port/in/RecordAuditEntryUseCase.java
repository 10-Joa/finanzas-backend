package com.finanzas.audit.application.port.in;

import com.finanzas.shared.domain.EntityChangedEvent;
import reactor.core.publisher.Mono;

/** Guarda en el historial un cambio que anunció otro módulo. */
public interface RecordAuditEntryUseCase {

    Mono<Void> record(EntityChangedEvent event);
}
