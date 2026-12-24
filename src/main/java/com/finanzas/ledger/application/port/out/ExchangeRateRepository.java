package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.LocalDate;
import java.util.Currency;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ExchangeRateRepository {

    /** Inserta; un duplicado (mismo par, día y origen) lanza DuplicateKeyException. */
    Mono<ExchangeRate> save(WorkspaceId workspaceId, ExchangeRate rate);

    /** Inserta o, si ya hay uno del mismo par, día y origen, cambia su valor y conserva su id. Devuelve el guardado. */
    Mono<ExchangeRate> upsert(WorkspaceId workspaceId, ExchangeRate rate);

    /** El más reciente de ese par con fecha igual o anterior a {@code onOrBefore}; ante igual fecha, el manual. Vacío si no hay. */
    Mono<ExchangeRate> findLatest(WorkspaceId workspaceId, Currency from, Currency to, LocalDate onOrBefore);

    /** Del más reciente al más antiguo; las monedas son filtros opcionales (null = todas). */
    Flux<ExchangeRate> list(WorkspaceId workspaceId, Currency from, Currency to);
}
