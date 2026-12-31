package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.CardStatementRepository;
import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: estados de cuenta en PostgreSQL (tabla card_statements). Los montos están en la moneda de la
 * tarjeta, así que se une con accounts para leerla; la clave foránea compuesta impide mezclar espacios.
 */
@Repository
class R2dbcCardStatementRepository implements CardStatementRepository {

    private static final String SELECT = "SELECT s.account_id, s.period, s.closing_date, s.due_date, s.statement_amount, "
            + "s.minimum_payment, s.paid_at, s.extra_amount, s.total_amount, a.currency FROM card_statements s "
            + "JOIN accounts a ON a.id = s.account_id AND a.workspace_id = s.workspace_id "
            + "WHERE s.workspace_id = :ws AND s.account_id = :account";

    private final DatabaseClient db;

    R2dbcCardStatementRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Flux<CardStatement> findByAccount(WorkspaceId workspaceId, UUID accountId) {
        return db.sql(SELECT + " ORDER BY s.period DESC")
                .bind("ws", workspaceId.value())
                .bind("account", accountId)
                .map((row, metadata) -> toStatement(row))
                .all();
    }

    @Override
    public Mono<CardStatement> find(WorkspaceId workspaceId, UUID accountId, StatementPeriod period) {
        return db.sql(SELECT + " AND s.period = :period")
                .bind("ws", workspaceId.value())
                .bind("account", accountId)
                .bind("period", period.toString())
                .map((row, metadata) -> toStatement(row))
                .one();
    }

    @Override
    public Mono<CardStatement> upsert(WorkspaceId workspaceId, CardStatement statement) {
        GenericExecuteSpec spec = db.sql("INSERT INTO card_statements (workspace_id, account_id, period, closing_date, "
                        + "due_date, statement_amount, minimum_payment, extra_amount, total_amount) "
                        + "VALUES (:ws, :account, :period, :closing, :due, :amount, :minimum, :extra, :total) "
                        + "ON CONFLICT (account_id, period) DO UPDATE SET closing_date = EXCLUDED.closing_date, "
                        + "due_date = EXCLUDED.due_date, statement_amount = EXCLUDED.statement_amount, "
                        + "minimum_payment = EXCLUDED.minimum_payment, extra_amount = EXCLUDED.extra_amount, "
                        + "total_amount = EXCLUDED.total_amount, updated_at = now()")
                .bind("ws", workspaceId.value())
                .bind("account", statement.accountId())
                .bind("period", statement.period().toString())
                .bind("closing", statement.closingDate())
                .bind("due", statement.dueDate());
        spec = Sql.bind(spec, "amount", statement.statementAmount() == null ? null : statement.statementAmount().amount(), BigDecimal.class);
        spec = Sql.bind(spec, "minimum", statement.minimumPayment() == null ? null : statement.minimumPayment().amount(), BigDecimal.class);
        spec = Sql.bind(spec, "extra", statement.extraAmount(), BigDecimal.class);
        spec = Sql.bind(spec, "total", statement.totalAmount() == null ? null : statement.totalAmount().amount(), BigDecimal.class);
        return spec.fetch().rowsUpdated().thenReturn(statement);
    }

    private static CardStatement toStatement(Row row) {
        Currency currency = Currency.getInstance(row.get("currency", String.class).strip());
        BigDecimal amount = row.get("statement_amount", BigDecimal.class);
        BigDecimal minimum = row.get("minimum_payment", BigDecimal.class);
        BigDecimal total = row.get("total_amount", BigDecimal.class);
        return new CardStatement(
                row.get("account_id", UUID.class),
                StatementPeriod.parse(row.get("period", String.class)),
                row.get("closing_date", LocalDate.class),
                row.get("due_date", LocalDate.class),
                amount == null ? null : new Money(amount, currency),
                minimum == null ? null : new Money(minimum, currency),
                Sql.instant(row.get("paid_at", OffsetDateTime.class)),
                row.get("extra_amount", BigDecimal.class),
                total == null ? null : new Money(total, currency));
    }
}
