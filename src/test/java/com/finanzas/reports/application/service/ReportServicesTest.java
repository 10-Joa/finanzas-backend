package com.finanzas.reports.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.TestClock;
import com.finanzas.reports.application.readmodel.MonthlyReport;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.reports.application.readmodel.WeeklyReport;
import com.finanzas.reports.support.FakeReportQuery;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ReportServicesTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceAccess viewer = new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.VIEWER);
    private final FakeReportQuery query = new FakeReportQuery();
    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private DayOfWeek weekStart = DayOfWeek.MONDAY;
    private CardCriterion criterion = CardCriterion.ON_PAYMENT;
    private String currency = "PEN";
    private final WorkspaceSettingsProvider settings = id -> id.equals(ws)
            ? Mono.just(new WorkspaceSettings(id, Currency.getInstance(currency), ZoneId.of("America/Lima"), weekStart, criterion))
            : Mono.empty();
    private final WeeklyReportService weekly = new WeeklyReportService(settings, query);
    private final MonthlyReportService monthly = new MonthlyReportService(settings, query, clock);

    private static LocalDate d(String date) {
        return LocalDate.parse(date);
    }

    private static PeriodTotals totals(String start, String income, String expense) {
        return new PeriodTotals(d(start), new BigDecimal(income), new BigDecimal(expense));
    }

    private static ReportTransaction tx(String date, String note) {
        return new ReportTransaction(UUID.randomUUID(), d(date), "EXPENSE", "POSTED", BigDecimal.TEN, "PEN", UUID.randomUUID(),
                null, null, null, null, UUID.randomUUID(), note, null, null, UUID.randomUUID(), Instant.EPOCH, 0);
    }

    private MonthlyReport month(String from, String to) {
        return monthly.monthly(viewer, from == null ? null : d(from), to == null ? null : d(to), null).block();
    }

    @Test
    void las_semanas_salen_completas_aunque_crucen_de_mes() {
        WeeklyReport report = weekly.weekly(viewer, "2026-12").block();   // 1 dic es martes; 31 dic, jueves

        assertThat(query.range).isEqualTo(new DateRange(d("2026-11-30"), d("2027-01-03")));
        assertThat(report.weeks()).extracting(PeriodTotals::start).containsExactly(
                d("2026-11-30"), d("2026-12-07"), d("2026-12-14"), d("2026-12-21"), d("2026-12-28"));
        assertThat(report.days()).hasSize(35);
    }

    @Test
    void la_semana_puede_empezar_en_domingo() {
        weekStart = DayOfWeek.SUNDAY;

        WeeklyReport report = weekly.weekly(viewer, "2026-12").block();

        assertThat(query.range).isEqualTo(new DateRange(d("2026-11-29"), d("2027-01-02")));
        assertThat(report.weeks()).extracting(PeriodTotals::start).startsWith(d("2026-11-29"), d("2026-12-06"));
    }

    @Test
    void un_mes_de_semanas_exactas_no_agrega_dias() {
        weekly.weekly(viewer, "2027-02").block();   // empieza lunes y termina domingo

        assertThat(query.range).isEqualTo(new DateRange(d("2027-02-01"), d("2027-02-28")));
    }

    @Test
    void cada_total_va_en_su_semana_y_las_demas_quedan_en_cero() {
        query.totals.add(totals("2026-12-07", "380.00", "429.70"));

        WeeklyReport report = weekly.weekly(viewer, "2026-12").block();

        assertThat(report.weeks().get(1).net()).isEqualByComparingTo("-49.70");
        assertThat(report.weeks().get(0).income()).isEqualByComparingTo("0");
        assertThat(report.weeks().get(2).expense()).isEqualByComparingTo("0");
    }

    @Test
    void los_movimientos_van_en_su_dia_en_orden_y_un_dia_sin_movimientos_sale_vacio() {
        query.transactions.add(tx("2026-12-09", "Mercado"));
        query.transactions.add(tx("2026-12-09", "Comida"));

        WeeklyReport report = weekly.weekly(viewer, "2026-12").block();

        assertThat(report.days().get(9).date()).isEqualTo(d("2026-12-09"));
        assertThat(report.days().get(9).transactions()).extracting(ReportTransaction::note).containsExactly("Mercado", "Comida");
        assertThat(report.days().get(10).transactions()).isEmpty();
    }

    @Test
    void usa_el_espacio_del_acceso_y_su_criterio_de_tarjetas() {
        criterion = CardCriterion.ON_PURCHASE;

        weekly.weekly(viewer, "2026-12").block();
        assertThat(query.workspaceId).isEqualTo(ws);
        assertThat(query.criterion).isEqualTo(CardCriterion.ON_PURCHASE);

        criterion = CardCriterion.ON_PAYMENT;
        month(null, null);
        assertThat(query.criterion).isEqualTo(CardCriterion.ON_PAYMENT);
    }

    @Test
    void el_mes_es_obligatorio_y_debe_ser_valido() {
        for (String bad : new String[] {null, " ", "2026", "2026-13", "12-2026", "2026-12-01", "0000-01", "9999-12"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> weekly.weekly(viewer, bad).block()).field())
                    .as("month=%s", bad).isEqualTo("month");
        }
    }

    @Test
    void sin_fechas_el_mensual_abarca_seis_meses_hasta_hoy_en_la_zona_del_espacio() {
        clock.advance(Duration.ofDays(25).minusHours(12));   // 2027-01-01 03:00 UTC = 31 de diciembre en Lima

        MonthlyReport report = month(null, null);

        assertThat(query.range).isEqualTo(new DateRange(d("2026-07-01"), d("2026-12-31")));
        assertThat(report.months()).hasSize(6);
    }

    @Test
    void completa_la_fecha_que_falte() {
        month(null, "2026-03-15");
        assertThat(query.range).isEqualTo(new DateRange(d("2025-10-01"), d("2026-03-15")));

        month("2026-11-10", null);
        assertThat(query.range).isEqualTo(new DateRange(d("2026-11-10"), d("2026-12-07")));

        month("2027-05-10", null);   // un inicio futuro no es un rango al revés
        assertThat(query.range).isEqualTo(new DateRange(d("2027-05-10"), d("2027-05-10")));
    }

    @Test
    void hay_una_fila_por_mes_y_los_meses_vacios_cuentan_en_el_promedio() {
        query.totals.add(totals("2026-10-01", "4200.00", "3490.00"));
        query.totals.add(totals("2026-12-01", "1000.00", "1000.01"));

        MonthlyReport report = month("2026-10-15", "2026-12-10");

        assertThat(report.months()).extracting(PeriodTotals::start)
                .containsExactly(d("2026-10-01"), d("2026-11-01"), d("2026-12-01"));
        assertThat(report.averageIncome()).isEqualByComparingTo("1733.33");
        assertThat(report.averageExpense()).isEqualByComparingTo("1496.67");
    }

    @Test
    void los_promedios_se_redondean_a_los_decimales_de_la_moneda_base() {
        currency = "JPY";
        query.totals.add(totals("2026-11-01", "101", "0"));

        assertThat(month("2026-11-01", "2026-12-31").averageIncome()).isEqualTo(new BigDecimal("51"));
    }

    @Test
    void la_tasa_de_ahorro_es_neto_entre_ingresos_y_falta_si_no_hubo_ingresos() {
        assertThat(MonthlyReport.savingsRate(totals("2026-12-01", "4200", "3490"))).isEqualByComparingTo("0.1690");
        assertThat(MonthlyReport.savingsRate(totals("2026-12-01", "100", "150"))).isEqualByComparingTo("-0.5");
        assertThat(MonthlyReport.savingsRate(totals("2026-12-01", "0", "150"))).isNull();
    }

    @Test
    void limita_a_la_cuenta_indicada() {
        UUID account = UUID.randomUUID();

        monthly.monthly(viewer, null, null, account).block();

        assertThat(query.accountId).isEqualTo(account);
    }

    @Test
    void un_rango_al_reves_es_invalid_range() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> month("2026-12-02", "2026-12-01")).code())
                .isEqualTo("INVALID_RANGE");
    }

    @Test
    void el_rango_admite_hasta_120_meses_y_anios_razonables() {
        assertThat(month("2017-01-31", "2026-12-01").months()).hasSize(120);
        assertThat(Expect.thrown(ValidationException.class, () -> month("2016-12-31", "2026-12-01")).field()).isEqualTo("from");
        assertThat(Expect.thrown(ValidationException.class, () -> month("0000-01-01", null)).field()).isEqualTo("from");
        assertThat(Expect.thrown(ValidationException.class, () -> month(null, "9999-12-31")).field()).isEqualTo("to");
    }

    @Test
    void un_espacio_que_ya_no_existe_responde_no_encontrado() {
        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), viewer.userId(), WorkspaceRole.OWNER);

        Expect.thrown(NotFoundException.class, () -> weekly.weekly(other, "2026-12").block());
        Expect.thrown(NotFoundException.class, () -> monthly.monthly(other, null, null, null).block());
    }
}
