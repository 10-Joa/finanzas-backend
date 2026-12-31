package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CardMonthTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    private static Account card(Integer closingDay, Integer dueDay) {
        return Account.create(new WorkspaceId(UUID.randomUUID()), "Visa", AccountType.CREDIT_CARD, null, Money.of("0", "PEN"), null,
                closingDay, dueDay, null);
    }

    private static CardDay day(String date, String spent, String extraSpent, String paid, String extraPaid) {
        return new CardDay(LocalDate.parse(date), new BigDecimal(spent), new BigDecimal(extraSpent), new BigDecimal(paid), new BigDecimal(extraPaid));
    }

    private static CardStatement statement(Account card, String period, String closing, String due) {
        return CardStatement.of(card, StatementPeriod.parse(period), LocalDate.parse(closing), LocalDate.parse(due), null, null, null);
    }

    private final Account visa = card(20, 5);
    private final CardCycles cycles = new CardCycles(visa, List.of());

    @Test
    void el_dia_del_corte_es_del_periodo_que_cierra_y_el_siguiente_ya_no() {
        assertThat(cycles.periodOf(LocalDate.of(2026, 11, 20))).isEqualTo(YearMonth.of(2026, 11));
        assertThat(cycles.periodOf(LocalDate.of(2026, 11, 21))).isEqualTo(YearMonth.of(2026, 12));
    }

    @Test
    void las_fechas_del_estado_de_cuenta_mandan_sobre_los_dias_de_la_tarjeta() {
        CardCycles real = new CardCycles(visa, List.of(statement(visa, "2026-11", "2026-11-23", "2026-12-09")));

        assertThat(real.periodOf(LocalDate.of(2026, 11, 23))).isEqualTo(YearMonth.of(2026, 11));
        assertThat(real.due(YearMonth.of(2026, 11))).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(real.closing(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void sin_dias_el_periodo_es_el_mes_y_se_ajusta_a_los_meses_cortos() {
        CardCycles plain = new CardCycles(card(null, null), List.of());

        assertThat(plain.closing(YearMonth.of(2026, 2))).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(plain.due(YearMonth.of(2026, 2))).isNull();
        assertThat(cycles.due(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(new CardCycles(card(5, 25), List.of()).due(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2026, 12, 25));
    }

    @Test
    void suma_cada_moneda_en_su_periodo_y_el_pago_va_al_que_ya_cerro() {
        List<CardMonth> months = CardMonth.of(cycles, List.of(day("2026-11-10", "300", "20", "0", "0"), day("2026-11-20", "50", "0", "0", "0"),
                day("2026-12-03", "80", "5", "420", "3")), TODAY, 3);

        assertThat(months).extracting(CardMonth::period).containsExactly(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10));
        CardMonth open = months.get(0);
        CardMonth closed = months.get(1);
        assertThat(open.spent()).isEqualByComparingTo("80");
        assertThat(open.extraSpent()).isEqualByComparingTo("5");
        assertThat(open.paid()).isEqualByComparingTo("0");
        assertThat(closed.spent()).isEqualByComparingTo("350");
        assertThat(closed.extraSpent()).isEqualByComparingTo("20");
        assertThat(closed.paid()).isEqualByComparingTo("420");
        assertThat(closed.extraPaid()).isEqualByComparingTo("3");
    }

    @Test
    void si_el_periodo_cerrado_no_tenia_nada_el_pago_es_un_adelanto_del_abierto() {
        List<CardMonth> months = CardMonth.of(cycles, List.of(day("2026-12-01", "80", "0", "80", "0")), TODAY, 2);

        assertThat(months.get(0).paid()).isEqualByComparingTo("80");
        assertThat(months.get(1).paid()).isEqualByComparingTo("0");
    }

    @Test
    void con_estado_de_cuenta_el_pago_es_suyo_aunque_no_haya_compras_anotadas() {
        CardCycles real = new CardCycles(visa, List.of(statement(visa, "2026-11", "2026-11-20", "2026-12-05")));

        List<CardMonth> months = CardMonth.of(real, List.of(day("2026-12-01", "0", "0", "80", "0")), TODAY, 2);

        assertThat(months.get(1).paid()).isEqualByComparingTo("80");
        assertThat(months.get(1).statement()).isNotNull();
    }

    @Test
    void lo_que_cae_antes_del_primer_periodo_no_se_cuenta() {
        assertThat(CardMonth.of(cycles, List.of(day("2026-01-10", "300", "0", "10", "0")), TODAY, 2))
                .allSatisfy(m -> assertThat(m.spent().add(m.paid())).isEqualByComparingTo("0"));
    }
}
