package com.finanzas.shared.domain;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finanzas.identity.support.Expect;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void un_exponente_enorme_se_rechaza_sin_intentar_redondearlo() {
        for (String huge : new String[] {"1E100000000", "1E-100000000"}) {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> Expect.thrown(ValidationException.class, () -> Money.of(huge, "PEN")));
        }
    }

    @Test
    void redondea_a_los_decimales_de_la_moneda() {
        assertThat(Money.of("10.005", "PEN").amount()).isEqualByComparingTo("10.01");
        assertThat(Money.of("10.5", "JPY").amount()).isEqualByComparingTo("11");
    }

    @Test
    void convierte_con_el_tipo_de_cambio_y_redondea_una_sola_vez() {
        Money usd = Money.of("12.00", "USD");
        Money pen = usd.convertTo(java.util.Currency.getInstance("PEN"), new BigDecimal("3.74"));
        assertThat(pen.amount()).isEqualByComparingTo("44.88");
        assertThat(pen.currency().getCurrencyCode()).isEqualTo("PEN");
        // 0.01 USD x 3.745 = 0.03745 -> 0.04 (redondeo al final, no antes)
        assertThat(Money.of("0.01", "USD").convertTo(java.util.Currency.getInstance("PEN"), new BigDecimal("3.745")).amount())
                .isEqualByComparingTo("0.04");
        // la moneda origen no cambia
        assertThat(usd.amount()).isEqualByComparingTo("12.00");
    }

    @Test
    void no_mezcla_monedas() {
        assertThatThrownBy(() -> Money.of("1", "PEN").plus(Money.of("1", "USD")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cuotas_la_ultima_absorbe_el_resto() {
        List<Money> cuotas = Money.of("3400.00", "PEN").splitInto(6);
        assertThat(cuotas).hasSize(6);
        assertThat(cuotas.get(0).amount()).isEqualByComparingTo("566.67");
        assertThat(cuotas.get(5).amount()).isEqualByComparingTo("566.65");
        BigDecimal suma = cuotas.stream().map(Money::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(suma).isEqualByComparingTo("3400.00");
    }

    @Test
    void reparto_exacto_no_cambia_nada() {
        List<Money> cuotas = Money.of("1200.00", "USD").splitInto(4);
        assertThat(cuotas).allSatisfy(c -> assertThat(c.amount()).isEqualByComparingTo("300.00"));
    }
}
