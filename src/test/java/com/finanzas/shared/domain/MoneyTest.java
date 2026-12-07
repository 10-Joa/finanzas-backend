package com.finanzas.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void redondea_a_los_decimales_de_la_moneda() {
        assertThat(Money.of("10.005", "PEN").amount()).isEqualByComparingTo("10.01");
        assertThat(Money.of("10.5", "JPY").amount()).isEqualByComparingTo("11");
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
