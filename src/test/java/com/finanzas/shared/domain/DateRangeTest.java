package com.finanzas.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class DateRangeTest {

    @Test
    void rechaza_un_rango_invertido() {
        assertThatThrownBy(() -> new DateRange(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("anterior");
    }

    @Test
    void un_mes_completo_incluye_ambos_extremos() {
        DateRange diciembre = DateRange.ofMonth(YearMonth.of(2026, 12));
        assertThat(diciembre.from()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(diciembre.to()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(diciembre.days()).isEqualTo(31);
        assertThat(diciembre.contains(LocalDate.of(2026, 12, 31))).isTrue();
        assertThat(diciembre.contains(LocalDate.of(2027, 1, 1))).isFalse();
    }
}
