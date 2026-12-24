package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.ExchangeRateRepository;
import com.finanzas.ledger.domain.ExchangeRate;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: tipos de cambio en PostgreSQL (tabla exchange_rates). Toda sentencia lleva workspace_id. */
@Repository
class R2dbcExchangeRateRepository implements ExchangeRateRepository {

    private static final String SELECT = "SELECT id, from_currency, to_currency, date, rate, source FROM exchange_rates "
            + "WHERE workspace_id = :ws";

    private final DatabaseClient db;

    R2dbcExchangeRateRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<ExchangeRate> save(WorkspaceId workspaceId, ExchangeRate rate) {
        return insert(workspaceId, rate, "").fetch().rowsUpdated().thenReturn(rate);
    }

    @Override
    public Mono<ExchangeRate> upsert(WorkspaceId workspaceId, ExchangeRate rate) {
        return insert(workspaceId, rate, " ON CONFLICT (workspace_id, from_currency, to_currency, date, source) "
                + "DO UPDATE SET rate = excluded.rate RETURNING id, from_currency, to_currency, date, rate, source")
                .map((row, metadata) -> toRate(row)).one();
    }

    private GenericExecuteSpec insert(WorkspaceId workspaceId, ExchangeRate rate, String onConflict) {
        return db.sql("INSERT INTO exchange_rates (id, workspace_id, from_currency, to_currency, date, rate, source) "
                        + "VALUES (:id, :ws, :from, :to, :date, :rate, :source)" + onConflict)
                .bind("id", rate.id())
                .bind("ws", workspaceId.value())
                .bind("from", rate.from().getCurrencyCode())
                .bind("to", rate.to().getCurrencyCode())
                .bind("date", rate.date())
                .bind("rate", rate.rate())
                .bind("source", rate.source().name());
    }

    @Override
    public Mono<ExchangeRate> findLatest(WorkspaceId workspaceId, Currency from, Currency to, LocalDate onOrBefore) {
        return db.sql(SELECT + " AND from_currency = :from AND to_currency = :to AND date <= :on "
                        + "ORDER BY date DESC, (source = 'MANUAL') DESC, created_at DESC LIMIT 1")
                .bind("ws", workspaceId.value())
                .bind("from", from.getCurrencyCode())
                .bind("to", to.getCurrencyCode())
                .bind("on", onOrBefore)
                .map((row, metadata) -> toRate(row))
                .first();
    }

    @Override
    public Flux<ExchangeRate> list(WorkspaceId workspaceId, Currency from, Currency to) {
        StringBuilder sql = new StringBuilder(SELECT);
        if (from != null) {
            sql.append(" AND from_currency = :from");
        }
        if (to != null) {
            sql.append(" AND to_currency = :to");
        }
        sql.append(" ORDER BY date DESC, (source = 'MANUAL') DESC, created_at DESC");
        GenericExecuteSpec spec = db.sql(sql.toString()).bind("ws", workspaceId.value());
        if (from != null) {
            spec = spec.bind("from", from.getCurrencyCode());
        }
        if (to != null) {
            spec = spec.bind("to", to.getCurrencyCode());
        }
        return spec.map((row, metadata) -> toRate(row)).all();
    }

    private static ExchangeRate toRate(Row row) {
        return new ExchangeRate(
                row.get("id", UUID.class),
                Currency.getInstance(row.get("from_currency", String.class).strip()),
                Currency.getInstance(row.get("to_currency", String.class).strip()),
                row.get("date", LocalDate.class),
                row.get("rate", BigDecimal.class),
                ExchangeRate.Source.valueOf(row.get("source", String.class)));
    }
}
