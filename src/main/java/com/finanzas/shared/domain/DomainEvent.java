package com.finanzas.shared.domain;

import java.time.Instant;

/** Un hecho de negocio ya ocurrido (por ejemplo, TransactionPosted). Otros módulos reaccionan sin acoplarse. */
public interface DomainEvent {

    Instant occurredAt();
}
