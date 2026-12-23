package com.finanzas.recurring.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class NextRunCalculatorTest {

    private static LocalDate first(String month, String start, int day) {
        return NextRunCalculator.firstFrom(YearMonth.parse(month), LocalDate.parse(start), day);
    }

    @Test
    void en_un_mes_corto_toca_su_ultimo_dia() {
        assertThat(NextRunCalculator.occurrenceIn(YearMonth.parse("2027-02"), 31)).isEqualTo("2027-02-28");
        assertThat(NextRunCalculator.occurrenceIn(YearMonth.parse("2028-02"), 30)).isEqualTo("2028-02-29");
        assertThat(NextRunCalculator.occurrenceIn(YearMonth.parse("2027-04"), 31)).isEqualTo("2027-04-30");
        assertThat(NextRunCalculator.occurrenceIn(YearMonth.parse("2027-03"), 31)).isEqualTo("2027-03-31");
    }

    @Test
    void no_toca_antes_de_la_fecha_de_inicio() {
        assertThat(first("2026-12", "2026-12-05", 5)).isEqualTo("2026-12-05");
        assertThat(first("2026-12", "2026-12-06", 5)).isEqualTo("2027-01-05");
        assertThat(first("2026-12", "2027-03-10", 15)).isEqualTo("2027-03-15");
        assertThat(first("2026-12", "2027-01-31", 30)).isEqualTo("2027-02-28");
    }

    @Test
    void un_inicio_antiguo_no_retrocede_del_mes_pedido() {
        assertThat(first("2026-12", "2020-01-01", 5)).isEqualTo("2026-12-05");
    }
}
