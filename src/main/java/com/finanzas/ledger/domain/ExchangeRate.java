package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Tipo de cambio de un día: {@code rate} son unidades de {@code to} por 1 unidad de {@code from} (3.74 = 3.74 PEN por 1 USD). */
public record ExchangeRate(UUID id, Currency from, Currency to, LocalDate date, BigDecimal rate, Source source) {

    public enum Source { MANUAL, API }

    private static final int SCALE = 8;
    private static final BigDecimal MAX_RATE = new BigDecimal("9999999999");

    public ExchangeRate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(source, "source");
        rate = rate.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** Un tipo de cambio escrito por la persona. */
    public static ExchangeRate manual(Currency from, Currency to, LocalDate date, BigDecimal rate) {
        if (date == null) {
            throw new ValidationException("date", "La fecha es obligatoria");
        }
        if (from.equals(to)) {
            throw new ValidationException("toCurrency", "La moneda de destino debe ser distinta de la de origen");
        }
        if (rate == null || rate.signum() <= 0) {
            throw new ValidationException("rate", "El tipo de cambio debe ser mayor que cero");
        }
        if (rate.compareTo(MAX_RATE) > 0) {
            throw new ValidationException("rate", "El tipo de cambio es demasiado grande");
        }
        if (rate.setScale(SCALE, RoundingMode.HALF_UP).signum() <= 0) {
            throw new ValidationException("rate", "El tipo de cambio es demasiado pequeño");
        }
        return new ExchangeRate(UUID.randomUUID(), from, to, date, rate, Source.MANUAL);
    }

    /** El tipo de cambio inverso (1 / rate, 8 decimales); vacío si al redondear daría cero. */
    public Optional<BigDecimal> inverseRate() {
        BigDecimal inverse = BigDecimal.ONE.divide(rate, SCALE, RoundingMode.HALF_UP);
        return inverse.signum() > 0 ? Optional.of(inverse) : Optional.empty();
    }
}
