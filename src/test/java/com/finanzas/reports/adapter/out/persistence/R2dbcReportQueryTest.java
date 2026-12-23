package com.finanzas.reports.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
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
        bank = account("Banco", "BANK", "PEN");
        usd = account("Dólares", "BANK", "USD");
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
}
