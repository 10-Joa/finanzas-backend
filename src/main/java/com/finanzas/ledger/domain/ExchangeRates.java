package com.finanzas.ledger.domain;

import java.math.BigDecimal;
import java.util.Optional;

/** Reglas para elegir el tipo de cambio que se usa cuando hay uno guardado directo, uno inverso o ambos. */
public final class ExchangeRates {

    private ExchangeRates() {
    }

    /**
     * El tipo de cambio de {@code from} a {@code to}. {@code direct} es el último guardado de from→to y {@code reverse}
     * el último de to→from (se invierte: 1 / rate). Gana el más reciente; si tienen la misma fecha, el directo.
     * Cualquiera puede ser null.
     */
    public static Optional<BigDecimal> effectiveRate(ExchangeRate direct, ExchangeRate reverse) {
        Optional<BigDecimal> inverted = reverse == null ? Optional.empty() : reverse.inverseRate();
        if (direct == null) {
            return inverted;
        }
        if (reverse != null && inverted.isPresent() && reverse.date().isAfter(direct.date())) {
            return inverted;
        }
        return Optional.of(direct.rate());
    }
}
