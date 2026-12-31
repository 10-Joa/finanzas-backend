package com.finanzas.recurring.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.ValidationException;
import com.finanzas.identity.support.Expect;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ScheduleTest {

    private static LocalDate d(String date) {
        return LocalDate.parse(date);
    }

    private static Schedule monthly(int day) {
        return new Schedule(day, null);
    }

    private static Schedule weekly(DayOfWeek day) {
        return new Schedule(null, day);
    }

    private static LocalDate first(String from, String start, int day) {
        return monthly(day).firstFrom(d(from), d(start));
    }

    @Test
    void en_un_mes_corto_toca_su_ultimo_dia() {
        assertThat(first("2027-02-01", "2020-01-01", 31)).isEqualTo("2027-02-28");
        assertThat(first("2028-02-01", "2020-01-01", 30)).isEqualTo("2028-02-29");
        assertThat(first("2027-04-01", "2020-01-01", 31)).isEqualTo("2027-04-30");
        assertThat(first("2027-03-01", "2020-01-01", 31)).isEqualTo("2027-03-31");
    }

    @Test
    void no_toca_antes_de_la_fecha_de_inicio() {
        assertThat(first("2026-12-01", "2026-12-05", 5)).isEqualTo("2026-12-05");
        assertThat(first("2026-12-01", "2026-12-06", 5)).isEqualTo("2027-01-05");
        assertThat(first("2026-12-01", "2027-03-10", 15)).isEqualTo("2027-03-15");
        assertThat(first("2026-12-01", "2027-01-31", 30)).isEqualTo("2027-02-28");
        // 2026-12-24 es jueves
        assertThat(weekly(DayOfWeek.THURSDAY).firstFrom(d("2026-12-24"), d("2026-12-24"))).isEqualTo("2026-12-24");
        assertThat(weekly(DayOfWeek.WEDNESDAY).firstFrom(d("2026-12-24"), d("2026-12-24"))).isEqualTo("2026-12-30");
    }

    @Test
    void un_inicio_antiguo_no_retrocede_del_mes_o_la_semana_pedidos() {
        assertThat(first("2026-12-20", "2020-01-01", 5)).isEqualTo("2026-12-05");
        assertThat(weekly(DayOfWeek.MONDAY).firstFrom(d("2026-12-24"), d("2020-01-01"))).isEqualTo("2026-12-21");
        assertThat(weekly(DayOfWeek.SUNDAY).firstFrom(d("2026-12-24"), d("2020-01-01"))).isEqualTo("2026-12-27");
    }

    @Test
    void la_semanal_va_de_siete_en_siete_dias_y_su_clave_es_la_semana_iso() {
        Schedule friday = weekly(DayOfWeek.FRIDAY);
        assertThat(friday.after(d("2026-12-25"))).isEqualTo("2027-01-01");
        assertThat(friday.periodKey(d("2026-12-25"))).isEqualTo("2026-W52");
        assertThat(friday.periodKey(d("2027-01-01"))).isEqualTo("2026-W53");   // la semana empezó en 2026
        assertThat(friday.periodKey(d("2027-01-08"))).isEqualTo("2027-W01");
        assertThat(monthly(5).periodKey(d("2027-01-05"))).isEqualTo("2027-01");
    }

    @Test
    void es_un_dia_del_mes_o_uno_de_la_semana() {
        assertThat(Expect.thrown(ValidationException.class, () -> new Schedule(5, DayOfWeek.MONDAY)).field()).isEqualTo("dayOfWeek");
        assertThat(Expect.thrown(ValidationException.class, () -> new Schedule(null, null)).field()).isEqualTo("dayOfMonth");
    }
}
