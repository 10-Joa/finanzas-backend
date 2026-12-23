package com.finanzas.reports.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.support.Expect;
import com.finanzas.identity.support.TestClock;
import com.finanzas.reports.application.readmodel.CategoryReport;
import com.finanzas.reports.application.readmodel.CategoryTotal;
import com.finanzas.reports.application.readmodel.CommitmentTotal;
import com.finanzas.reports.application.readmodel.CommitmentsReport;
import com.finanzas.reports.application.readmodel.NetSavingsReport;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.support.FakeReportQuery;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Categorías, ahorro neto, compromisos y exportación. */
class FullReportServicesTest {

    private static final UUID FOOD = UUID.randomUUID();
    private static final UUID GYM = UUID.randomUUID();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceAccess viewer = new WorkspaceAccess(ws, new UserId(UUID.randomUUID()), WorkspaceRole.VIEWER);
    private final FakeReportQuery query = new FakeReportQuery();
    private final TestClock clock = new TestClock();   // 2026-12-07 10:00 en Lima
    private CardCriterion criterion = CardCriterion.ON_PAYMENT;
    private final WorkspaceSettingsProvider settings = id -> id.equals(ws)
            ? Mono.just(new WorkspaceSettings(id, Currency.getInstance("PEN"), ZoneId.of("America/Lima"), DayOfWeek.MONDAY, criterion))
            : Mono.empty();
    private final CategoryReportService categories = new CategoryReportService(settings, query, clock);
    private final MonthlyReportService monthly = new MonthlyReportService(settings, query, clock);
    private final CommitmentsReportService commitments = new CommitmentsReportService(settings, query, clock);
    private final ExportTransactionsService export = new ExportTransactionsService(settings, query, clock);

    private static LocalDate d(String date) {
        return date == null ? null : LocalDate.parse(date);
    }

    private static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    private CategoryReport.Row compared(String amount, String previous) {
        query.ranges.clear();
        query.categories.clear();
        query.previous.clear();
        query.categories.add(new CategoryTotal(FOOD, "Comida", n(amount)));
        if (previous != null) {
            query.previous.add(new CategoryTotal(FOOD, "Comida", n(previous)));
        }
        return categories.byCategory(viewer, d("2026-12-01"), d("2026-12-31"), "avg6m").block().rows().get(0);
    }

    private DateRange exported(String from, String to) {
        return export.export(viewer, d(from), d(to)).block().range();
    }

    @Test
    void comida_1500_contra_un_promedio_de_1480_sube_1_35_por_ciento() {
        CategoryReport.Row row = compared("1500.00", "8880.00");

        assertThat(row.average()).isEqualByComparingTo("1480");
        assertThat(row.variationPct()).isEqualByComparingTo("1.35");
        assertThat(query.ranges).containsExactly(new DateRange(d("2026-12-01"), d("2026-12-31")),
                new DateRange(d("2026-06-01"), d("2026-11-30")));
    }

    @Test
    void gastar_menos_es_una_variacion_negativa_y_sin_promedio_no_hay_variacion() {
        assertThat(compared("740.00", "8880.00").variationPct()).isEqualByComparingTo("-50");
        CategoryReport.Row fresh = compared("100.00", null);
        assertThat(fresh.average()).isEqualByComparingTo("0");
        assertThat(fresh.variationPct()).isNull();
        assertThat(compared("100.00", "0.02").variationPct()).isNull();   // el promedio se redondea a 0.00
    }

    @Test
    void sin_comparar_no_se_consulta_el_promedio() {
        criterion = CardCriterion.ON_PURCHASE;
        query.categories.add(new CategoryTotal(FOOD, "Comida", n("10")));

        CategoryReport.Row row = categories.byCategory(viewer, null, null, null).block().rows().get(0);

        assertThat(row.average()).isNull();
        assertThat(row.variationPct()).isNull();
        assertThat(query.ranges).containsExactly(new DateRange(d("2026-12-01"), d("2026-12-31")));
        assertThat(query.criterion).isEqualTo(CardCriterion.ON_PURCHASE);
        assertThat(query.workspaceId).isEqualTo(ws);
    }

    @Test
    void el_pago_de_tarjetas_va_en_su_fila_y_tambien_se_compara() {
        query.categories.add(new CategoryTotal(null, null, n("300")));
        query.categories.add(new CategoryTotal(GYM, "Gimnasio", n("90")));
        query.previous.add(new CategoryTotal(null, null, n("1200")));

        CategoryReport report = categories.byCategory(viewer, null, null, "avg6m").block();

        assertThat(report.rows()).extracting(CategoryReport.Row::name).containsExactly("Pago de tarjetas", "Gimnasio");
        assertThat(report.rows().get(0).categoryId()).isNull();
        assertThat(report.rows().get(0).average()).isEqualByComparingTo("200");
    }

    @Test
    void solo_se_compara_con_avg6m() {
        for (String bad : new String[] {"", "avg3m", "AVG6M"}) {
            assertThat(Expect.thrown(ValidationException.class, () -> categories.byCategory(viewer, null, null, bad).block()).field())
                    .isEqualTo("compare");
        }
    }

    @Test
    void compras_con_tarjeta_sin_promedio() {
        query.categories.add(new CategoryTotal(FOOD, "Comida", n("400")));

        CategoryReport report = categories.cardPurchases(viewer, d("2026-11-10"), d("2026-11-20")).block();

        assertThat(query.range).isEqualTo(new DateRange(d("2026-11-10"), d("2026-11-20")));
        assertThat(report.rows().get(0).average()).isNull();
    }

    @Test
    void completa_las_fechas_con_el_mes_en_curso() {
        assertThat(exported(null, null)).isEqualTo(new DateRange(d("2026-12-01"), d("2026-12-31")));
        assertThat(exported(null, "2026-03-15")).isEqualTo(new DateRange(d("2026-03-01"), d("2026-03-15")));
        assertThat(exported("2026-10-05", null)).isEqualTo(new DateRange(d("2026-10-05"), d("2026-12-31")));
        assertThat(exported("2027-02-10", null)).isEqualTo(new DateRange(d("2027-02-10"), d("2027-02-28")));
    }

    @Test
    void las_fechas_se_comprueban_como_en_los_demas_reportes() {
        assertThat(Expect.thrown(BusinessRuleException.class, () -> exported("2026-12-02", "2026-12-01")).code()).isEqualTo("INVALID_RANGE");
        assertThat(Expect.thrown(ValidationException.class, () -> exported("2016-12-31", "2026-12-01")).field()).isEqualTo("from");
        assertThat(Expect.thrown(ValidationException.class, () -> exported(null, "9999-12-31")).field()).isEqualTo("to");
    }

    @Test
    void el_ahorro_neto_cuenta_los_meses_completos_hasta_el_que_esta_en_curso() {
        query.totals.add(new PeriodTotals(d("2026-11-01"), n("4200.00"), n("3490.00")));
        query.totals.add(new PeriodTotals(d("2026-12-01"), n("1000.00"), n("1080.00")));

        NetSavingsReport report = monthly.netSavings(viewer, 3).block();

        assertThat(query.range).isEqualTo(new DateRange(d("2026-10-01"), d("2026-12-31")));
        assertThat(query.accountId).isNull();
        assertThat(report.months()).extracting(m -> m.net().intValue()).containsExactly(0, 710, -80);
        assertThat(report.average()).isEqualByComparingTo("210");
        assertThat(report.savingsRate()).isEqualByComparingTo("0.1212");   // 630 ÷ 5200
        query.totals.clear();
        assertThat(monthly.netSavings(viewer, 1).block().savingsRate()).isNull();
    }

    @Test
    void la_cantidad_de_meses_tiene_limites() {
        for (int bad : new int[] {0, -1, 25}) {
            assertThat(Expect.thrown(ValidationException.class, () -> monthly.netSavings(viewer, bad).block()).field()).isEqualTo("months");
        }
        assertThat(monthly.netSavings(viewer, 24).block().months()).hasSize(24);
        for (int bad : new int[] {0, 13}) {
            assertThat(Expect.thrown(ValidationException.class, () -> commitments.commitments(viewer, bad).block()).field()).isEqualTo("months");
        }
        assertThat(commitments.commitments(viewer, 12).block().months()).hasSize(12);
    }

    @Test
    void los_compromisos_suman_por_mes_y_tipo_en_la_moneda_base() {
        query.rates.put("USD", n("3.75"));
        query.commitments.add(new CommitmentTotal(d("2026-12-01"), CommitmentTotal.Kind.INSTALLMENT, "PEN", n("417.00")));
        query.commitments.add(new CommitmentTotal(d("2026-12-01"), CommitmentTotal.Kind.INSTALLMENT, "USD", n("40.00")));
        query.commitments.add(new CommitmentTotal(d("2026-12-01"), CommitmentTotal.Kind.PLANNED, null, n("500.00")));
        query.commitments.add(new CommitmentTotal(d("2027-02-01"), CommitmentTotal.Kind.RECURRING, "PEN", n("90.00")));

        CommitmentsReport report = commitments.commitments(viewer, 3).block();

        assertThat(query.range).isEqualTo(new DateRange(d("2026-12-01"), d("2027-02-28")));
        assertThat(query.ratesOn).isEqualTo(d("2026-12-07"));
        assertThat(report.months()).extracting(CommitmentsReport.Month::start)
                .containsExactly(d("2026-12-01"), d("2027-01-01"), d("2027-02-01"));
        CommitmentsReport.Month december = report.months().get(0);
        assertThat(december.installments()).isEqualByComparingTo("567");
        assertThat(december.plannedPayments()).isEqualByComparingTo("500");
        assertThat(december.recurring()).isEqualByComparingTo("0");
        assertThat(december.total()).isEqualByComparingTo("1067");
        assertThat(report.months().get(1).total()).isEqualByComparingTo("0");
        assertThat(report.months().get(2).total()).isEqualByComparingTo("90");
    }

    @Test
    void sin_tipo_de_cambio_se_avisa_en_vez_de_dar_un_total_incompleto() {
        query.commitments.add(new CommitmentTotal(d("2026-12-01"), CommitmentTotal.Kind.RECURRING, "USD", n("40.00")));

        assertThat(Expect.thrown(BusinessRuleException.class, () -> commitments.commitments(viewer, 3).block()).code())
                .isEqualTo("EXCHANGE_RATE_REQUIRED");
    }

    @Test
    void si_todo_esta_en_la_moneda_base_no_hace_falta_tipo_de_cambio() {
        query.commitments.add(new CommitmentTotal(d("2026-12-01"), CommitmentTotal.Kind.RECURRING, "PEN", n("40.00")));

        assertThat(commitments.commitments(viewer, 1).block().months().get(0).recurring()).isEqualByComparingTo("40");
        assertThat(query.ratesOn).isNull();
    }

    @Test
    void un_espacio_que_ya_no_existe_responde_no_encontrado() {
        WorkspaceAccess other = new WorkspaceAccess(new WorkspaceId(UUID.randomUUID()), viewer.userId(), WorkspaceRole.OWNER);

        Expect.thrown(NotFoundException.class, () -> categories.byCategory(other, null, null, null).block());
        Expect.thrown(NotFoundException.class, () -> monthly.netSavings(other, 6).block());
        Expect.thrown(NotFoundException.class, () -> commitments.commitments(other, 3).block());
        Expect.thrown(NotFoundException.class, () -> export.export(other, null, null).block());
    }
}
