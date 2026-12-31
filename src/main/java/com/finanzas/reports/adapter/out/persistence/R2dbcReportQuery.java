package com.finanzas.reports.adapter.out.persistence;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.CategoryTotal;
import com.finanzas.reports.application.readmodel.CommitmentTotal;
import com.finanzas.reports.application.readmodel.ExportedTransaction;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.Map;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: los reportes leen las tablas de los demás módulos con SQL directo (solo lectura). Toda sentencia
 * lleva workspace_id. Las cuentas se unen aunque estén archivadas o borradas: su historia sigue contando.
 */
@Repository
class R2dbcReportQuery implements ReportQueryPort {

    /** El monto en la moneda base: la foto guardada o, si la cuenta ya está en la moneda base, el mismo monto. */
    private static final String BASE = "COALESCE(t.amount_base, t.amount)";

    /** Un egreso al pagar: el dinero que sale de una cuenta que no es tarjeta, incluido el pago de una tarjeta. */
    private static final String EXPENSE_ON_PAYMENT = "a.type <> 'CREDIT_CARD' "
            + "AND (t.type = 'EXPENSE' OR (t.type = 'TRANSFER' AND ta.type = 'CREDIT_CARD'))";

    private static final String EXPENSE_ON_PURCHASE = "t.type = 'EXPENSE'";

    /**
     * Al pagar: cuenta el dinero que entra o sale de las cuentas que NO son tarjeta, incluido el pago de una tarjeta.
     * Lo que pasa dentro de las tarjetas (compras, devoluciones, traspasos de deuda entre tarjetas) no suma.
     */
    private static final String TOTALS_ON_PAYMENT =
            "COALESCE(SUM(" + BASE + ") FILTER (WHERE t.type = 'INCOME' AND a.type <> 'CREDIT_CARD'), 0) AS income, "
            + "COALESCE(SUM(" + BASE + ") FILTER (WHERE " + EXPENSE_ON_PAYMENT + "), 0) AS expense ";

    /** Al comprar: ingresos y egresos de todas las cuentas; ninguna transferencia suma. */
    private static final String TOTALS_ON_PURCHASE =
            "COALESCE(SUM(" + BASE + ") FILTER (WHERE t.type = 'INCOME'), 0) AS income, "
            + "COALESCE(SUM(" + BASE + ") FILTER (WHERE " + EXPENSE_ON_PURCHASE + "), 0) AS expense ";

    private static final String TABLES = "FROM transactions t "
            + "JOIN accounts a ON a.id = t.account_id AND a.workspace_id = t.workspace_id "
            + "LEFT JOIN accounts ta ON ta.id = t.to_account_id AND ta.workspace_id = t.workspace_id ";

    private static final String CATEGORY = "LEFT JOIN categories c ON c.id = t.category_id AND c.workspace_id = t.workspace_id ";

    private static final String IN_RANGE = "WHERE t.workspace_id = :ws AND t.deleted_at IS NULL AND t.date BETWEEN :from AND :to ";

    private static final String FROM = TABLES + IN_RANGE;

    private static final String POSTED = "AND t.status = 'POSTED' ";

    /**
     * Pagos sin hacer de los meses pedidos ({@code p}: espacio, primer y último día). Las reglas recurrentes cuentan desde su
     * próxima fecha y solo en los meses en que no generaron su movimiento: el que ya generaron va con los PLANNED o está
     * pagado. La clave es la de {@code RecurringRule.idempotencyKey}. De los PLANNED cuentan los egresos y los pagos de
     * tarjeta; los ingresos y las demás transferencias entre cuentas propias no son pagos.
     */
    private static final String COMMITMENTS = """
            WITH p AS (SELECT CAST(:ws AS uuid) AS ws, CAST(:from AS date) AS first_day, CAST(:to AS date) AS last_day)
            SELECT CAST(date_trunc('month', CAST(i.due_date AS timestamp)) AS date) AS month, 'INSTALLMENT' AS kind, a.currency,
                   SUM(i.estimated_amount) AS amount
            FROM p JOIN installments i ON i.workspace_id = p.ws AND i.due_date BETWEEN p.first_day AND p.last_day
            JOIN installment_plans ip ON ip.id = i.plan_id AND ip.workspace_id = i.workspace_id AND ip.deleted_at IS NULL
            JOIN accounts a ON a.id = ip.card_account_id AND a.workspace_id = i.workspace_id
            WHERE i.status = 'PENDING'
            GROUP BY 1, 3
            UNION ALL
            SELECT CAST(date_trunc('month', CAST(t.date AS timestamp)) AS date), 'PLANNED', NULL,
                   SUM(COALESCE(t.amount_base, t.amount))
            FROM p JOIN transactions t ON t.workspace_id = p.ws AND t.date BETWEEN p.first_day AND p.last_day
            JOIN accounts a ON a.id = t.account_id AND a.workspace_id = t.workspace_id
            LEFT JOIN accounts ta ON ta.id = t.to_account_id AND ta.workspace_id = t.workspace_id
            WHERE t.status = 'PLANNED' AND t.deleted_at IS NULL
              AND (t.type = 'EXPENSE' OR (t.type = 'TRANSFER' AND ta.type = 'CREDIT_CARD' AND a.type <> 'CREDIT_CARD'))
            GROUP BY 1
            UNION ALL
            SELECT CAST(date_trunc('month', CAST(o.due AS timestamp)) AS date), 'RECURRING', a.currency, SUM(r.amount)
            FROM p JOIN recurring_rules r ON r.workspace_id = p.ws AND r.active AND r.deleted_at IS NULL AND r.type = 'EXPENSE'
            JOIN accounts a ON a.id = r.account_id AND a.workspace_id = r.workspace_id
            CROSS JOIN LATERAL (
                SELECT LEAST(CAST(m.month AS date) + r.day_of_month - 1, CAST(m.month + INTERVAL '1 month' AS date) - 1) AS due,
                       to_char(m.month, 'YYYY-MM') AS period
                FROM generate_series(CAST(p.first_day AS timestamp), CAST(p.last_day AS timestamp), INTERVAL '1 month') AS m(month)
                WHERE r.day_of_month IS NOT NULL AND m.month >= date_trunc('month', CAST(r.next_run AS timestamp))
                UNION ALL
                SELECT CAST(w.week AS date) + r.day_of_week - 1, to_char(w.week, 'IYYY-"W"IW')
                FROM generate_series(date_trunc('week', CAST(p.first_day AS timestamp)), CAST(p.last_day AS timestamp), INTERVAL '1 week') AS w(week)
                WHERE r.day_of_week IS NOT NULL AND w.week >= date_trunc('week', CAST(r.next_run AS timestamp))
            ) AS o
            WHERE o.due BETWEEN p.first_day AND p.last_day AND (r.end_date IS NULL OR r.end_date >= o.due)
              AND NOT EXISTS (SELECT 1 FROM transactions g WHERE g.workspace_id = r.workspace_id
                              AND g.idempotency_key = 'rule:' || r.id || ':' || o.period)
            GROUP BY 1, 3""";

    /** El más reciente, directo o invertido; con la misma fecha, el directo (como al registrar un movimiento). */
    private static final String RATES = """
            SELECT DISTINCT ON (currency) currency, rate
            FROM (SELECT CASE WHEN to_currency = CAST(:base AS char(3)) THEN from_currency ELSE to_currency END AS currency,
                         CASE WHEN to_currency = CAST(:base2 AS char(3)) THEN rate ELSE ROUND(1 / rate, 8) END AS rate,
                         to_currency = CAST(:base3 AS char(3)) AS direct, date, source, created_at
                  FROM exchange_rates
                  WHERE workspace_id = :ws AND date <= :on
                    AND CAST(:base4 AS char(3)) IN (from_currency, to_currency)) AS r
            WHERE rate > 0
            ORDER BY currency, date DESC, direct DESC, (source = 'MANUAL') DESC, created_at DESC""";

    private static final int EXPORT_FETCH_SIZE = 500;

    private final DatabaseClient db;

    R2dbcReportQuery(DatabaseClient db) {
        this.db = db;
    }

    /** Como el rango empieza en el primer día de una semana, basta contar de 7 en 7 días: sirve para lunes y para domingo. */
    @Override
    public Flux<PeriodTotals> totalsByWeek(WorkspaceId workspaceId, DateRange weeks, CardCriterion criterion) {
        String sql = "SELECT CAST(:first AS date) + (t.date - CAST(:first2 AS date)) / 7 * 7 AS start, " + totals(criterion)
                + FROM + POSTED + "GROUP BY 1 ORDER BY 1";
        return bindRange(db.sql(sql), workspaceId, weeks)
                .bind("first", weeks.from())
                .bind("first2", weeks.from())
                .map(R2dbcReportQuery::toTotals)
                .all();
    }

    @Override
    public Flux<PeriodTotals> totalsByMonth(WorkspaceId workspaceId, DateRange range, UUID accountId, CardCriterion criterion) {
        String sql = "SELECT CAST(date_trunc('month', CAST(t.date AS timestamp)) AS date) AS start, " + totals(criterion)
                + FROM + POSTED
                + (accountId == null ? "" : "AND (t.account_id = :account OR t.to_account_id = :account2) ")
                + "GROUP BY 1 ORDER BY 1";
        GenericExecuteSpec spec = bindRange(db.sql(sql), workspaceId, range);
        if (accountId != null) {
            spec = spec.bind("account", accountId).bind("account2", accountId);
        }
        return spec.map(R2dbcReportQuery::toTotals).all();
    }

    @Override
    public Flux<ReportTransaction> transactions(WorkspaceId workspaceId, DateRange range) {
        String sql = "SELECT t.id, t.date, t.type, t.status, t.amount, a.currency, t.account_id, t.to_account_id, t.to_amount, "
                + "t.exchange_rate, t.amount_base, t.category_id, t.note, t.project_id, t.project_item_id, t.created_by, "
                + "t.created_at, t.version " + FROM + "ORDER BY t.date, t.created_at, t.id";
        return bindRange(db.sql(sql), workspaceId, range).map(R2dbcReportQuery::toTransaction).all();
    }

    @Override
    public Flux<CategoryTotal> expensesByCategory(WorkspaceId workspaceId, DateRange range, CardCriterion criterion) {
        return byCategory(workspaceId, range, switch (criterion) {
            case ON_PAYMENT -> EXPENSE_ON_PAYMENT;
            case ON_PURCHASE -> EXPENSE_ON_PURCHASE;
        });
    }

    @Override
    public Flux<CategoryTotal> cardPurchasesByCategory(WorkspaceId workspaceId, DateRange range) {
        return byCategory(workspaceId, range, "t.type = 'EXPENSE' AND a.type = 'CREDIT_CARD'");
    }

    private Flux<CategoryTotal> byCategory(WorkspaceId workspaceId, DateRange range, String condition) {
        String sql = "SELECT c.id, c.name, SUM(" + BASE + ") AS amount " + TABLES + CATEGORY + IN_RANGE + POSTED
                + "AND " + condition + " GROUP BY c.id, c.name ORDER BY amount DESC, c.name, c.id";
        return bindRange(db.sql(sql), workspaceId, range)
                .map(row -> new CategoryTotal(row.get("id", UUID.class), row.get("name", String.class), row.get("amount", BigDecimal.class)))
                .all();
    }

    @Override
    public Flux<CommitmentTotal> commitments(WorkspaceId workspaceId, DateRange months) {
        return bindRange(db.sql(COMMITMENTS), workspaceId, months)
                .map(row -> new CommitmentTotal(row.get("month", LocalDate.class), CommitmentTotal.Kind.valueOf(row.get("kind", String.class)),
                        row.get("currency", String.class), row.get("amount", BigDecimal.class)))
                .all();
    }

    @Override
    public Mono<Map<String, BigDecimal>> ratesTo(WorkspaceId workspaceId, Currency base, LocalDate on) {
        String code = base.getCurrencyCode();
        return db.sql(RATES).bind("base", code).bind("base2", code).bind("base3", code).bind("base4", code)
                .bind("ws", workspaceId.value()).bind("on", on)
                .map(row -> Map.entry(row.get("currency", String.class), row.get("rate", BigDecimal.class)))
                .all().collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    @Override
    public Flux<ExportedTransaction> export(WorkspaceId workspaceId, DateRange range, Language language) {
        String sql = "SELECT t.date, t.type, t.status, " + accountLabel("a", language) + " AS account, c.name AS category, t.amount, a.currency, t.exchange_rate, "
                + BASE + " AS amount_base, t.note, pr.name AS project, " + accountLabel("ta", language) + " AS to_account " + TABLES + CATEGORY
                + "LEFT JOIN projects pr ON pr.id = t.project_id AND pr.workspace_id = t.workspace_id "
                + IN_RANGE + "ORDER BY t.date, t.created_at, t.id";
        return bindRange(db.sql(sql), workspaceId, range)
                .filter((statement, next) -> next.execute(statement.fetchSize(EXPORT_FETCH_SIZE)))
                .map(R2dbcReportQuery::toExported)
                .all();
    }

    /**
     * El nombre de la cuenta o, si otra se llama igual, con su tipo y moneda: «Interbank (Cuenta de ahorro PEN)». Es el mismo
     * texto que reconoce la importación ({@code AccountName}); una prueba comprueba que coinciden.
     */
    private static String accountLabel(String a, Language language) {
        return """
                CASE WHEN EXISTS (SELECT 1 FROM accounts o WHERE o.workspace_id = %1$s.workspace_id AND o.deleted_at IS NULL
                                  AND lower(o.name) = lower(%1$s.name) AND o.id <> %1$s.id)
                THEN %1$s.name || ' (' || CASE %1$s.type WHEN 'CASH' THEN '%2$s' WHEN 'SAVINGS' THEN '%3$s'
                     WHEN 'CREDIT_CARD' THEN '%4$s'
                     ELSE (SELECT ct.name FROM account_types ct WHERE ct.id = %1$s.custom_type_id) END
                     || ' ' || %1$s.currency || ')'
                ELSE %1$s.name END""".formatted(a, language.pick("Efectivo", "Cash"), language.pick("Cuenta de ahorro", "Savings account"),
                language.pick("Tarjeta de crédito", "Credit card"));
    }

    private static ExportedTransaction toExported(Readable row) {
        return new ExportedTransaction(
                row.get("date", LocalDate.class),
                row.get("type", String.class),
                row.get("status", String.class),
                row.get("account", String.class),
                row.get("category", String.class),
                row.get("amount", BigDecimal.class),
                row.get("currency", String.class),
                row.get("exchange_rate", BigDecimal.class),
                row.get("amount_base", BigDecimal.class),
                row.get("note", String.class),
                row.get("project", String.class),
                row.get("to_account", String.class));
    }

    private static String totals(CardCriterion criterion) {
        return switch (criterion) {
            case ON_PAYMENT -> TOTALS_ON_PAYMENT;
            case ON_PURCHASE -> TOTALS_ON_PURCHASE;
        };
    }

    private static GenericExecuteSpec bindRange(GenericExecuteSpec spec, WorkspaceId workspaceId, DateRange range) {
        return spec.bind("ws", workspaceId.value()).bind("from", range.from()).bind("to", range.to());
    }

    private static PeriodTotals toTotals(Readable row) {
        return new PeriodTotals(row.get("start", LocalDate.class), row.get("income", BigDecimal.class),
                row.get("expense", BigDecimal.class));
    }

    private static ReportTransaction toTransaction(Readable row) {
        return new ReportTransaction(
                row.get("id", UUID.class),
                row.get("date", LocalDate.class),
                row.get("type", String.class),
                row.get("status", String.class),
                row.get("amount", BigDecimal.class),
                row.get("currency", String.class).strip(),
                row.get("account_id", UUID.class),
                row.get("to_account_id", UUID.class),
                row.get("to_amount", BigDecimal.class),
                row.get("exchange_rate", BigDecimal.class),
                row.get("amount_base", BigDecimal.class),
                row.get("category_id", UUID.class),
                row.get("note", String.class),
                row.get("project_id", UUID.class),
                row.get("project_item_id", UUID.class),
                row.get("created_by", UUID.class),
                row.get("created_at", OffsetDateTime.class).toInstant(),
                row.get("version", Integer.class));
    }
}
