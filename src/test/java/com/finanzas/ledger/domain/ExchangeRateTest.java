package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class ExchangeRateTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency PEN = Currency.getInstance("PEN");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 4);

    @Test
    void crea_un_tipo_de_cambio_manual_con_8_decimales() {
        ExchangeRate r = ExchangeRate.manual(USD, PEN, DAY, new BigDecimal("3.74"));
        assertThat(r.source()).isEqualTo(ExchangeRate.Source.MANUAL);
        assertThat(r.from()).isEqualTo(USD);
        assertThat(r.to()).isEqualTo(PEN);
        assertThat(r.rate()).isEqualByComparingTo("3.74");
        assertThat(r.rate().scale()).isEqualTo(8);
    }

    @Test
    void rechaza_monedas_iguales_valores_no_positivos_y_fecha_vacia() {
        assertThat(Expect.thrown(ValidationException.class, () -> ExchangeRate.manual(USD, USD, DAY, BigDecimal.ONE)).field()).isEqualTo("toCurrency");
        for (String bad : new String[] {"0", "-1", "0.000000001", "99999999999"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> ExchangeRate.manual(USD, PEN, DAY, new BigDecimal(bad))).field()).as(bad).isEqualTo("rate");
        }
        assertThat(Expect.thrown(ValidationException.class, () -> ExchangeRate.manual(USD, PEN, DAY, null)).field()).isEqualTo("rate");
        assertThat(Expect.thrown(ValidationException.class, () -> ExchangeRate.manual(USD, PEN, null, BigDecimal.ONE)).field()).isEqualTo("date");
    }

    @Test
    void el_inverso_es_uno_entre_la_tasa() {
        assertThat(ExchangeRate.manual(USD, PEN, DAY, new BigDecimal("4")).inverseRate().get()).isEqualByComparingTo("0.25");
        assertThat(ExchangeRate.manual(USD, PEN, DAY, new BigDecimal("3")).inverseRate().get()).isEqualByComparingTo("0.33333333");
    }

    @Test
    void si_el_inverso_redondea_a_cero_no_hay_inverso() {
        assertThat(ExchangeRate.manual(USD, PEN, DAY, new BigDecimal("9999999999")).inverseRate()).isEmpty();
    }
}
