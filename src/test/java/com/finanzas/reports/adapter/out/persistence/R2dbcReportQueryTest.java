package com.finanzas.reports.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.recurring.domain.RuleType;
import com.finanzas.reports.application.readmodel.CategoryTotal;
import com.finanzas.reports.application.readmodel.ExportedTransaction;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

/** El SQL de los reportes y su mapeo con R2DBC contra un PostgreSQL real. */
@Testcontainers(disabledWithoutDocker = true)
class R2dbcReportQueryTest {

    private static final DateRange DECEMBER_WEEKS = new DateRange(d("2026-11-30"), d("2027-01-03"));
    private static final DateRange DECEMBER = new DateRange(d("2026-12-01"), d("2026-12-31"));

    private DatabaseClient db;
    private R2dbcReportQuery query;
    private final UUID user = UUID.randomUUID();
    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private UUID cash;
    private UUID bank;
    private UUID usd;
    private UUID card;
    private UUID card2;
    private UUID income;
    private UUID expense;

    @BeforeEach
    void setUp() {
        db = PostgresDatabase.client();
        query = new R2dbcReportQuery(db);
        run("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user + "', '" + user + "@correo.com', 'x', 'Ana')");
        workspace(ws.value());
        cash = account("Efectivo", "CASH", "PEN");
        bank = account("Banco", "SAVINGS", "PEN");
        usd = account("Dólares", "SAVINGS", "USD");
        card = account("Visa", "CREDIT_CARD", "PEN");
        card2 = account("Amex", "CREDIT_CARD", "PEN");
        income = category("Sueldo", "INCOME");
        expense = category("Comida", "EXPENSE");
    }

    @Test
    void al_pagar_suma_el_pago_de_la_tarjeta_y_no_sus_compras() {
        cardMonth();

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "1000", "350");   // 50 en efectivo + 300 del pago
    }

    @Test
    void al_comprar_suma_la_compra_y_no_el_pago_de_la_tarjeta() {
        cardMonth();

        assertTotals(month(null, CardCriterion.ON_PURCHASE), "1000", "450");   // 50 en efectivo + 400 de la compra
    }

    /** Sueldo 1000, comida 50 en efectivo, compra de 400 con tarjeta y pago de 300 a la tarjeta. */
    private void cardMonth() {
        tx("2026-12-01", "INCOME", "1000", bank, null);
        tx("2026-12-02", "EXPENSE", "50", cash, null);
        tx("2026-12-03", "EXPENSE", "400", card, null);
        tx("2026-12-20", "TRANSFER", "300", bank, card);
    }

    @Test
    void una_transferencia_entre_cuentas_propias_no_cuenta_en_ningun_criterio() {
        tx("2026-12-05", "TRANSFER", "200", bank, cash);

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "0", "0");
        assertTotals(month(null, CardCriterion.ON_PURCHASE), "0", "0");
    }

    @Test
    void al_pagar_una_devolucion_en_la_tarjeta_o_un_traspaso_entre_tarjetas_no_suman() {
        tx("2026-12-05", "INCOME", "80", card, null);
        tx("2026-12-06", "TRANSFER", "500", card, card2);

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "0", "0");
        assertTotals(month(null, CardCriterion.ON_PURCHASE), "80", "0");
    }

    @Test
    void los_pendientes_los_borrados_y_los_de_otro_espacio_no_suman() {
        tx("2026-12-05", "EXPENSE", "10", cash, null);
        insert(ws.value(), "2026-12-06", "EXPENSE", "PLANNED", "999", cash, null, expense, null, null);
        run("UPDATE transactions SET deleted_at = now() WHERE id = '" + tx("2026-12-07", "EXPENSE", "77", cash, null) + "'");
        UUID other = UUID.randomUUID();
        workspace(other);
        insert(other, "2026-12-08", "EXPENSE", "POSTED", "55", account(other, "Caja", "CASH", "PEN"), null,
                category(other, "Comida", "EXPENSE"), null, null);

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "0", "10");
        assertThat(query.transactions(ws, DECEMBER).collectList().block()).extracting(ReportTransaction::status)
                .containsExactly("POSTED", "PLANNED");
    }

    @Test
    void otra_moneda_suma_su_equivalente_guardado_en_la_moneda_base() {
        insert(ws.value(), "2026-12-05", "EXPENSE", "POSTED", "10", usd, null, expense, "3.74", "37.40");
        insert(ws.value(), "2026-12-06", "TRANSFER", "POSTED", "100", usd, card, null, "3.74", "374.00");

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "0", "411.40");
    }

    @Test
    void archivar_o_borrar_una_cuenta_no_cambia_el_pasado() {
        tx("2026-12-05", "EXPENSE", "10", cash, null);
        run("UPDATE accounts SET archived = true, deleted_at = now() WHERE id = '" + cash + "'");

        assertTotals(month(null, CardCriterion.ON_PAYMENT), "0", "10");
    }

    @Test
    void limitar_a_una_cuenta_incluye_las_transferencias_que_le_llegan() {
        cardMonth();

        assertTotals(month(bank, CardCriterion.ON_PAYMENT), "1000", "300");
        assertTotals(month(card, CardCriterion.ON_PAYMENT), "0", "300");
        assertTotals(month(card, CardCriterion.ON_PURCHASE), "0", "400");
        assertTotals(month(cash, CardCriterion.ON_PAYMENT), "0", "50");
    }

    @Test
    void agrupa_por_mes_con_los_extremos_del_rango_incluidos() {
        tx("2026-10-14", "EXPENSE", "1", cash, null);
        tx("2026-10-15", "EXPENSE", "2", cash, null);
        tx("2026-10-31", "EXPENSE", "4", cash, null);
        tx("2026-12-10", "EXPENSE", "8", cash, null);
        tx("2026-12-11", "EXPENSE", "16", cash, null);

        List<PeriodTotals> months = query.totalsByMonth(ws, new DateRange(d("2026-10-15"), d("2026-12-10")), null,
                CardCriterion.ON_PAYMENT).collectList().block();

        assertThat(months).extracting(PeriodTotals::start).containsExactly(d("2026-10-01"), d("2026-12-01"));
        assertThat(months.get(0).expense()).isEqualByComparingTo("6");
        assertThat(months.get(1).expense()).isEqualByComparingTo("8");
    }

    @Test
    void agrupa_por_semana_que_empieza_en_lunes_o_en_domingo() {
        tx("2026-12-06", "EXPENSE", "1", cash, null);   // domingo
        tx("2026-12-07", "EXPENSE", "2", cash, null);   // lunes
        tx("2026-12-13", "EXPENSE", "4", cash, null);   // domingo

        List<PeriodTotals> monday = weeks(DECEMBER_WEEKS);
        assertThat(monday).extracting(PeriodTotals::start).containsExactly(d("2026-11-30"), d("2026-12-07"));
        assertThat(monday.get(1).expense()).isEqualByComparingTo("6");

        List<PeriodTotals> sunday = weeks(new DateRange(d("2026-11-29"), d("2027-01-02")));
        assertThat(sunday).extracting(PeriodTotals::start).containsExactly(d("2026-12-06"), d("2026-12-13"));
        assertThat(sunday.get(0).expense()).isEqualByComparingTo("3");
    }

    @Test
    void el_total_de_las_semanas_es_la_suma_de_su_detalle_diario() {
        for (int day = 1; day <= 31; day++) {
            String date = "2026-12-%02d".formatted(day);
            tx(date, "EXPENSE", day + ".10", cash, null);
            tx(date, "INCOME", "100", bank, null);
        }

        List<ReportTransaction> detail = query.transactions(ws, DECEMBER_WEEKS).collectList().block();
        for (PeriodTotals week : weeks(DECEMBER_WEEKS)) {
            DateRange range = new DateRange(week.start(), week.start().plusDays(6));
            assertThat(week.expense()).isEqualByComparingTo(sum(detail, range, "EXPENSE"));
            assertThat(week.income()).isEqualByComparingTo(sum(detail, range, "INCOME"));
        }
        assertThat(detail).hasSize(62);
        assertThat(detail).extracting(ReportTransaction::date).isSorted();
    }

    @Test
    void lee_todos_los_datos_de_un_movimiento() {
        UUID id = insert(ws.value(), "2026-12-05", "TRANSFER", "POSTED", "100", usd, cash, null, "3.74", "374.00");
        run("UPDATE transactions SET to_amount = 370, note = 'Cambio' WHERE id = '" + id + "'");

        ReportTransaction t = query.transactions(ws, DECEMBER).blockFirst();

        assertThat(t.id()).isEqualTo(id);
        assertThat(t.date()).isEqualTo(d("2026-12-05"));
        assertThat(t.currency()).isEqualTo("USD");
        assertThat(t.accountId()).isEqualTo(usd);
        assertThat(t.toAccountId()).isEqualTo(cash);
        assertThat(t.toAmount()).isEqualByComparingTo("370");
        assertThat(t.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(t.amountBase()).isEqualByComparingTo("374");
        assertThat(t.categoryId()).isNull();
        assertThat(t.note()).isEqualTo("Cambio");
        assertThat(t.createdBy()).isEqualTo(user);
        assertThat(t.createdAt()).isNotNull();
        assertThat(t.version()).isZero();
    }

    private String categories(CardCriterion criterion) {
        return rows(query.expensesByCategory(ws, DECEMBER, criterion).collectList().block());
    }

    private static String rows(List<CategoryTotal> totals) {
        return totals.stream().map(t -> t.name() + " " + t.amount().stripTrailingZeros().toPlainString()).collect(Collectors.joining(", "));
    }

    @Test
    void por_categoria_suma_lo_mismo_que_el_total_del_mes() {
        cardMonth();
        UUID gym = category("Gimnasio", "EXPENSE");
        insert(ws.value(), "2026-12-31", "EXPENSE", "POSTED", "90", cash, null, gym, null, null);
        insert(ws.value(), "2026-12-01", "EXPENSE", "POSTED", "10", usd, null, gym, "3.74", "37.40");
        insert(ws.value(), "2026-12-06", "EXPENSE", "PLANNED", "999", cash, null, gym, null, null);
        run("UPDATE transactions SET deleted_at = now() WHERE id = '" + tx("2026-12-07", "EXPENSE", "77", cash, null) + "'");
        tx("2027-01-01", "EXPENSE", "5", cash, null);
        run("UPDATE categories SET archived = true, deleted_at = now() WHERE id = '" + gym + "'");

        assertThat(categories(CardCriterion.ON_PAYMENT)).isEqualTo("null 300, Gimnasio 127.4, Comida 50");
        assertTotals(month(null, CardCriterion.ON_PAYMENT), "1000", "477.4");
        assertThat(categories(CardCriterion.ON_PURCHASE)).isEqualTo("Comida 450, Gimnasio 127.4");
        assertTotals(month(null, CardCriterion.ON_PURCHASE), "1000", "577.4");
        assertThat(rows(query.cardPurchasesByCategory(ws, DECEMBER).collectList().block())).isEqualTo("Comida 400");
        assertThat(query.expensesByCategory(new WorkspaceId(UUID.randomUUID()), DECEMBER, CardCriterion.ON_PURCHASE).collectList().block()).isEmpty();
    }

    private void rule(String type, String amount, UUID account, int day, String nextRun, String endDate, boolean active, UUID id) {
        run("INSERT INTO recurring_rules (id, workspace_id, name, type, amount, account_id, category_id, day_of_month, start_date, "
                + "end_date, active, next_run) VALUES ('%s', '%s', 'Regla', '%s', %s, '%s', '%s', %d, '2026-01-01', %s, %s, '%s')"
                .formatted(id, ws.value(), type, amount, account, type.equals("INCOME") ? income : expense, day,
                        endDate == null ? "NULL" : "'" + endDate + "'", active, nextRun));
    }

    private void rule(String amount, UUID account, int day, String nextRun, String endDate) {
        rule("EXPENSE", amount, account, day, nextRun, endDate, true, UUID.randomUUID());
    }

    /** Lo comprometido de diciembre a febrero: «mes tipo moneda monto». */
    private List<String> commitments() {
        return query.commitments(ws, new DateRange(d("2026-12-01"), d("2027-02-28"))).collectList().block().stream()
                .map(c -> c.month().getMonthValue() + " " + c.kind() + " " + c.currency() + " " + c.amount().stripTrailingZeros().toPlainString())
                .sorted().toList();
    }

    @Test
    void las_reglas_cuentan_desde_su_proxima_fecha_hasta_su_fin() {
        rule("90", cash, 5, "2027-01-05", null);           // diciembre ya se generó
        rule("40", usd, 31, "2026-12-31", "2027-01-31");   // el último día cuenta
        rule("7", cash, 31, "2026-12-31", "2027-02-27");   // en febrero caería el 28, ya terminada

        assertThat(commitments()).containsExactly("1 RECURRING PEN 97", "1 RECURRING USD 40", "12 RECURRING PEN 7",
                "12 RECURRING USD 40", "2 RECURRING PEN 90");
    }

    @Test
    void no_cuentan_los_ingresos_ni_las_reglas_en_pausa_o_borradas_ni_las_de_otro_espacio() {
        rule("INCOME", "4200", bank, 1, "2027-01-01", null, true, UUID.randomUUID());
        rule("EXPENSE", "90", cash, 5, "2027-01-05", null, false, UUID.randomUUID());
        rule("90", cash, 5, "2027-01-05", null);
        run("UPDATE recurring_rules SET deleted_at = now() WHERE active AND type = 'EXPENSE' AND workspace_id = '" + ws.value() + "'");

        assertThat(commitments()).isEmpty();
        rule("90", cash, 5, "2027-01-05", null);
        assertThat(query.commitments(new WorkspaceId(UUID.randomUUID()), DECEMBER_WEEKS).collectList().block()).isEmpty();
    }

    @Test
    void un_movimiento_ya_generado_por_su_regla_no_se_cuenta_dos_veces() {
        UUID rule = UUID.randomUUID();
        rule("EXPENSE", "90", cash, 28, "2026-12-28", null, true, rule);
        UUID generated = insert(ws.value(), "2026-12-28", "EXPENSE", "PLANNED", "95", cash, null, expense, null, null);
        String key = new RecurringRule(rule, ws, "Regla", RuleType.EXPENSE, new BigDecimal("90"), true, cash, expense, 28, null,
                d("2026-01-01"), null, true, d("2026-12-28")).idempotencyKey();   // si cambia su formato, esta prueba avisa
        run("UPDATE transactions SET idempotency_key = '" + key + "' WHERE id = '" + generated + "'");

        assertThat(commitments()).containsExactly("1 RECURRING PEN 90", "12 PLANNED null 95", "2 RECURRING PEN 90");
    }

    @Test
    void de_los_pendientes_cuentan_los_egresos_y_los_pagos_de_tarjeta() {
        insert(ws.value(), "2026-12-01", "EXPENSE", "PLANNED", "10", usd, null, expense, "3.74", "37.40");
        insert(ws.value(), "2026-12-31", "TRANSFER", "PLANNED", "300", bank, card, null, null, null);
        insert(ws.value(), "2026-12-10", "TRANSFER", "PLANNED", "1000", bank, cash, null, null, null);
        insert(ws.value(), "2026-12-10", "TRANSFER", "PLANNED", "1000", card, card2, null, null, null);
        insert(ws.value(), "2026-12-10", "INCOME", "PLANNED", "1000", bank, null, income, null, null);
        tx("2026-12-10", "EXPENSE", "1000", cash, null);
        run("UPDATE transactions SET deleted_at = now() WHERE id = '"
                + insert(ws.value(), "2026-12-10", "EXPENSE", "PLANNED", "1000", cash, null, expense, null, null) + "'");
        insert(ws.value(), "2027-03-01", "EXPENSE", "PLANNED", "1000", cash, null, expense, null, null);

        assertThat(commitments()).containsExactly("12 PLANNED null 337.4");
    }

    private UUID plan(UUID card) {
        UUID id = UUID.randomUUID();
        run("INSERT INTO installment_plans (id, workspace_id, card_account_id, description, principal_amount, installments_count, "
                + "first_due_date) VALUES ('%s', '%s', '%s', 'Laptop', 300, 3, '2026-12-15')".formatted(id, ws.value(), card));
        int number = 1;
        for (String due : new String[] {"2026-12-15", "2027-01-15", "2027-02-15", "2027-03-15"}) {
            run("INSERT INTO installments (workspace_id, plan_id, number, due_date, estimated_amount) VALUES ('%s', '%s', %d, '%s', 100)"
                    .formatted(ws.value(), id, number++, due));
        }
        return id;
    }

    @Test
    void cuentan_las_cuotas_pendientes_de_los_planes_vigentes() {
        run("UPDATE installments SET status = 'PAID' WHERE number = 1 AND plan_id = '" + plan(card) + "'");
        plan(card2);
        run("UPDATE installment_plans SET deleted_at = now() WHERE id = '" + plan(card) + "'");

        assertThat(commitments()).containsExactly("1 INSTALLMENT PEN 200", "12 INSTALLMENT PEN 100", "2 INSTALLMENT PEN 200");
    }

    private void rate(String from, String to, String date, String rate) {
        run("INSERT INTO exchange_rates (workspace_id, from_currency, to_currency, date, rate) VALUES ('%s', '%s', '%s', '%s', %s)"
                .formatted(ws.value(), from, to, date, rate));
    }

    private String rateOf(String currency) {
        BigDecimal rate = query.ratesTo(ws, Currency.getInstance("PEN"), d("2026-12-07")).block().get(currency);
        return rate == null ? null : rate.stripTrailingZeros().toPlainString();
    }

    @Test
    void usa_el_ultimo_tipo_de_cambio_directo_o_invertido() {
        rate("USD", "PEN", "2026-12-01", "3.70");
        rate("USD", "PEN", "2026-12-08", "9");      // futuro
        rate("USD", "EUR", "2026-12-06", "0.9");    // otra pareja
        assertThat(rateOf("USD")).isEqualTo("3.7");
        assertThat(rateOf("EUR")).isNull();
        rate("PEN", "USD", "2026-12-01", "0.5");    // misma fecha: gana el directo
        assertThat(rateOf("USD")).isEqualTo("3.7");
        rate("PEN", "USD", "2026-12-05", "0.25");
        assertThat(rateOf("USD")).isEqualTo("4");
        rate("PEN", "EUR", "2026-12-07", "0.3");
        assertThat(rateOf("EUR")).isEqualTo("3.33333333");
    }

    @Test
    void exporta_con_nombres_en_orden_y_por_partes() {
        UUID project = UUID.randomUUID();
        run("INSERT INTO projects (id, workspace_id, name) VALUES ('" + project + "', '" + ws.value() + "', 'Casa')");
        UUID transfer = insert(ws.value(), "2026-12-05", "TRANSFER", "PLANNED", "100", usd, card, null, "3.74", "374.00");
        run("UPDATE transactions SET note = 'Pago', project_id = '" + project + "' WHERE id = '" + transfer + "'");
        run("INSERT INTO transactions (workspace_id, date, type, amount, account_id, category_id, created_by) "
                + "SELECT '%s', '2026-12-06', 'EXPENSE', n, '%s', '%s', '%s' FROM generate_series(1, 1200) n"
                .formatted(ws.value(), cash, expense, user));
        run("UPDATE transactions SET deleted_at = now() WHERE amount = 1200 AND workspace_id = '" + ws.value() + "'");
        tx("2026-11-30", "EXPENSE", "1", cash, null);

        List<ExportedTransaction> rows = query.export(ws, DECEMBER, Language.SPANISH).collectList().block();

        assertThat(rows).hasSize(1200);
        ExportedTransaction first = rows.get(0);
        assertThat(first.status()).isEqualTo("PLANNED");
        assertThat(first.account()).isEqualTo("Dólares");
        assertThat(first.toAccount()).isEqualTo("Visa");
        assertThat(first.category()).isNull();
        assertThat(first.currency()).isEqualTo("USD");
        assertThat(first.exchangeRate()).isEqualByComparingTo("3.74");
        assertThat(first.amountBase()).isEqualByComparingTo("374");
        assertThat(first.note()).isEqualTo("Pago");
        assertThat(first.project()).isEqualTo("Casa");
        ExportedTransaction second = rows.get(1);
        assertThat(second.category()).isEqualTo("Comida");
        assertThat(second.exchangeRate()).isNull();
        assertThat(second.amountBase()).isEqualByComparingTo(second.amount());
        assertThat(query.export(ws, DECEMBER, Language.SPANISH).take(3).collectList().block()).hasSize(3);
        assertThat(query.export(new WorkspaceId(UUID.randomUUID()), DECEMBER, Language.SPANISH).collectList().block()).isEmpty();
    }

    private static BigDecimal sum(List<ReportTransaction> detail, DateRange range, String type) {
        return detail.stream().filter(t -> range.contains(t.date()) && t.type().equals(type))
                .map(ReportTransaction::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<PeriodTotals> weeks(DateRange range) {
        return query.totalsByWeek(ws, range, CardCriterion.ON_PAYMENT).collectList().block();
    }

    private PeriodTotals month(UUID account, CardCriterion criterion) {
        List<PeriodTotals> found = query.totalsByMonth(ws, DECEMBER, account, criterion).collectList().block();
        return found.isEmpty() ? PeriodTotals.empty(d("2026-12-01")) : found.get(0);
    }

    private static void assertTotals(PeriodTotals totals, String income, String expense) {
        assertThat(totals.income()).as("ingresos").isEqualByComparingTo(income);
        assertThat(totals.expense()).as("egresos").isEqualByComparingTo(expense);
    }

    private static LocalDate d(String date) {
        return LocalDate.parse(date);
    }

    private void workspace(UUID id) {
        run("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + id + "', 'Hogar', 'PEN', 'America/Lima')");
    }

    private UUID account(String name, String type, String currency) {
        return account(ws.value(), name, type, currency);
    }

    private UUID account(UUID workspace, String name, String type, String currency) {
        UUID id = UUID.randomUUID();
        run("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('%s', '%s', '%s', '%s', '%s')"
                .formatted(id, workspace, name, type, currency));
        return id;
    }

    private UUID category(String name, String kind) {
        return category(ws.value(), name, kind);
    }

    private UUID category(UUID workspace, String name, String kind) {
        UUID id = UUID.randomUUID();
        run("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('%s', '%s', '%s', '%s')".formatted(id, workspace, name, kind));
        return id;
    }

    private UUID tx(String date, String type, String amount, UUID account, UUID toAccount) {
        UUID category = type.equals("TRANSFER") ? null : type.equals("INCOME") ? income : expense;
        return insert(ws.value(), date, type, "POSTED", amount, account, toAccount, category, null, null);
    }

    private UUID insert(UUID workspace, String date, String type, String status, String amount, UUID account, UUID toAccount,
                        UUID category, String rate, String amountBase) {
        UUID id = UUID.randomUUID();
        run("INSERT INTO transactions (id, workspace_id, date, type, status, amount, account_id, to_account_id, category_id, "
                + "exchange_rate, amount_base, created_by) VALUES ('%s', '%s', '%s', '%s', '%s', %s, '%s', %s, %s, %s, %s, '%s')"
                .formatted(id, workspace, date, type, status, amount, account, quoted(toAccount), quoted(category), rate,
                        amountBase, user));
        return id;
    }

    private static String quoted(UUID id) {
        return id == null ? "NULL" : "'" + id + "'";
    }

    private void run(String sql) {
        db.sql(sql).fetch().rowsUpdated().block();
    }

    @Test
    void una_regla_semanal_cuenta_las_semanas_que_trae_cada_mes() {
        UUID rule = UUID.randomUUID();
        rule("EXPENSE", "400", cash, 1, "2026-12-14", null, true, rule);
        run("UPDATE recurring_rules SET day_of_month = NULL, day_of_week = 1, end_date = '2027-02-15' WHERE id = '" + rule + "'");
        // Lunes: 14, 21 y 28 de diciembre; 4, 11, 18 y 25 de enero; 1, 8 y 15 de febrero (la última)
        assertThat(commitments()).containsExactly("1 RECURRING PEN 1600", "12 RECURRING PEN 1200", "2 RECURRING PEN 1200");

        UUID generated = insert(ws.value(), "2026-12-14", "EXPENSE", "PLANNED", "410", cash, null, expense, null, null);
        String key = new RecurringRule(rule, ws, "Regla", RuleType.EXPENSE, new BigDecimal("400"), true, cash, expense, null,
                DayOfWeek.MONDAY, d("2026-01-01"), null, true, d("2026-12-14")).idempotencyKey();
        run("UPDATE transactions SET idempotency_key = '" + key + "' WHERE id = '" + generated + "'");
        assertThat(commitments()).contains("12 PLANNED null 410", "12 RECURRING PEN 800");
    }
}
