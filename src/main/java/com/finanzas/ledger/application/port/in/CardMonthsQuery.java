package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.CardMonth;
import java.util.UUID;
import reactor.core.publisher.Flux;

/** Lo gastado y lo pagado con una tarjeta en cada uno de sus periodos, el más reciente primero. Rol mínimo: VIEWER. */
public interface CardMonthsQuery {

    Flux<CardMonth> months(WorkspaceAccess access, UUID cardId);
}
