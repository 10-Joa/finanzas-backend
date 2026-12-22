package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class ExchangeRatesTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency PEN = Currency.getInstance("PEN");

    private static ExchangeRate rate(Currency from, Currency to, int day, String value) {
        return ExchangeRate.manual(from, to, LocalDate.of(2026, 12, day), new BigDecimal(value));
    }

    @Test
    void sin_ninguno_no_hay_tipo_de_cambio() {
        assertThat(ExchangeRates.effectiveRate(null, null)).isEmpty();
    }

    @Test
    void usa_el_directo_si_es_el_unico() {
        assertThat(ExchangeRates.effectiveRate(rate(USD, PEN, 4, "3.74"), null).get()).isEqualByComparingTo("3.74");
    }

    @Test
    void usa_el_inverso_invertido_si_es_el_unico() {
        assertThat(ExchangeRates.effectiveRate(null, rate(PEN, USD, 4, "0.25")).get()).isEqualByComparingTo("4");
    }

    @Test
    void gana_el_mas_reciente_y_con_igual_fecha_el_directo() {
        assertThat(ExchangeRates.effectiveRate(rate(USD, PEN, 4, "3.74"), rate(PEN, USD, 6, "0.25")).get()).isEqualByComparingTo("4");
        assertThat(ExchangeRates.effectiveRate(rate(USD, PEN, 6, "3.74"), rate(PEN, USD, 4, "0.25")).get()).isEqualByComparingTo("3.74");
        assertThat(ExchangeRates.effectiveRate(rate(USD, PEN, 5, "3.74"), rate(PEN, USD, 5, "0.25")).get()).isEqualByComparingTo("3.74");
    }
}
