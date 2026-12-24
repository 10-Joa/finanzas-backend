package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.ExchangeRate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Tipos de cambio del espacio: listar (VIEWER) y guardar o corregir uno manual (EDITOR). */
public interface ManageExchangeRatesUseCase {

    /** Del más reciente al más antiguo; {@code from} y {@code to} (monedas ISO) son filtros opcionales. */
    Flux<ExchangeRate> list(WorkspaceAccess access, String from, String to);

    /** Único por par, día y origen: repetirlo es 409 RATE_ALREADY_EXISTS. */
    Mono<ExchangeRate> create(WorkspaceAccess access, ExchangeRateCommand command);

    /** Guarda el manual de ese par y día; si ya había uno, lo reemplaza. */
    Mono<ExchangeRate> set(WorkspaceAccess access, ExchangeRateCommand command);
}
