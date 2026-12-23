package com.finanzas.reports.adapter.out.persistence;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Adaptador de salida: los reportes leen las tablas de ledger con SQL directo (solo lectura). Toda sentencia lleva
 * workspace_id. Las cuentas se unen aunque estén archivadas o borradas: su historia sigue contando.
 */
@Repository
class R2dbcReportQuery implements ReportQueryPort {

    /** El monto en la moneda base: la foto guardada o, si la cuenta ya está en la moneda base, el mismo monto. */
    private static final String BASE = "COALESCE(t.amount_base, t.amount)";

    /**
     * Al pagar: cuenta el dinero que entra o sale de las cuentas que NO son tarjeta, incluido el pago de una tarjeta.
     * Lo que pasa dentro de las tarjetas (compras, devoluciones, traspasos de deuda entre tarjetas) no suma.
     */
    private static final String TOTALS_ON_PAYMENT =
            "COALESCE(SUM(" + BASE + ") FILTER (WHERE t.type = 'INCOME' AND a.type <> 'CREDIT_CARD'), 0) AS income, "
            + "COALESCE(SUM(" + BASE + ") FILTER (WHERE a.type <> 'CREDIT_CARD' "
            + "AND (t.type = 'EXPENSE' OR (t.type = 'TRANSFER' AND ta.type = 'CREDIT_CARD'))), 0) AS expense ";

    /** Al comprar: ingresos y egresos de todas las cuentas; ninguna transferencia suma. */
    private static final String TOTALS_ON_PURCHASE =
            "COALESCE(SUM(" + BASE + ") FILTER (WHERE t.type = 'INCOME'), 0) AS income, "
            + "COALESCE(SUM(" + BASE + ") FILTER (WHERE t.type = 'EXPENSE'), 0) AS expense ";

    private static final String FROM = "FROM transactions t "
            + "JOIN accounts a ON a.id = t.account_id AND a.workspace_id = t.workspace_id "
            + "LEFT JOIN accounts ta ON ta.id = t.to_account_id AND ta.workspace_id = t.workspace_id "
            + "WHERE t.workspace_id = :ws AND t.deleted_at IS NULL AND t.date BETWEEN :from AND :to ";

    private static final String POSTED = "AND t.status = 'POSTED' ";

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
