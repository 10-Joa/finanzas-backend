package com.finanzas.ledger.application.service;

import com.finanzas.ledger.application.port.out.ExchangeRateRepository;
import com.finanzas.ledger.domain.ExchangeRates;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Optional;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Busca el último tipo de cambio guardado entre dos monedas, directo o invertido (ver {@link ExchangeRates}). */
@Component
class ExchangeRateLookup {

    private final ExchangeRateRepository rates;

    ExchangeRateLookup(ExchangeRateRepository rates) {
        this.rates = rates;
    }

    /** Unidades de {@code to} por 1 de {@code from}, con fecha igual o anterior a {@code onOrBefore}; vacío si no hay. */
    Mono<Optional<BigDecimal>> rate(WorkspaceId workspaceId, Currency from, Currency to, LocalDate onOrBefore) {
        return rates.findLatest(workspaceId, from, to, onOrBefore).map(Optional::of).defaultIfEmpty(Optional.empty())
                .flatMap(direct -> rates.findLatest(workspaceId, to, from, onOrBefore).map(Optional::of)
                        .defaultIfEmpty(Optional.empty())
                        .map(reverse -> ExchangeRates.effectiveRate(direct.orElse(null), reverse.orElse(null))));
    }
}
