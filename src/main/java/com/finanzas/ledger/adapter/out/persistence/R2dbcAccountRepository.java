package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.AccountType;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: cuentas en PostgreSQL (tabla accounts). Toda sentencia lleva workspace_id; un borrado lógico no existe. */
@Repository
class R2dbcAccountRepository implements AccountRepository {

    private static final String COLUMNS = "id, name, type, custom_type_id, currency, opening_balance, archived, payment_url, "
            + "closing_day, due_day, credit_limit, main_card_id";

    private final DatabaseClient db;

    R2dbcAccountRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Account> save(Account account) {
        GenericExecuteSpec spec = db.sql("INSERT INTO accounts (id, workspace_id, name, type, custom_type_id, currency, opening_balance, "
                        + "archived, payment_url, closing_day, due_day, credit_limit, main_card_id) "
                        + "VALUES (:id, :ws, :name, :type, :customType, :currency, :opening, :archived, :url, :closing, :due, :limit, :mainCard)")
                .bind("id", account.id())
                .bind("ws", account.workspaceId().value());
        spec = Sql.bind(spec, "mainCard", account.mainCardId(), UUID.class);
        return bindFields(spec, account).fetch().rowsUpdated().thenReturn(account);
    }

    @Override
    public Mono<Account> update(Account account) {
        GenericExecuteSpec spec = db.sql("UPDATE accounts SET name = :name, type = :type, custom_type_id = :customType, currency = :currency, "
                        + "opening_balance = :opening, archived = :archived, payment_url = :url, closing_day = :closing, "
                        + "due_day = :due, credit_limit = :limit, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("id", account.id())
                .bind("ws", account.workspaceId().value());
        return bindFields(spec, account).fetch().rowsUpdated().thenReturn(account);
    }

    @Override
    public Mono<Account> findById(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, "");
    }

    @Override
    public Mono<Account> findByIdForShare(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, " FOR SHARE");
    }

    @Override
    public Mono<Account> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, " FOR UPDATE");
    }

    private Mono<Account> find(WorkspaceId workspaceId, UUID id, String lock) {
        return db.sql("SELECT " + COLUMNS + " FROM accounts WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL" + lock)
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> toAccount(workspaceId, row))
                .one();
    }

    @Override
    public Mono<Account> findExtraOf(WorkspaceId workspaceId, UUID cardId) {
        return db.sql("SELECT " + COLUMNS + " FROM accounts WHERE main_card_id = :card AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("card", cardId)
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> toAccount(workspaceId, row))
                .one();
    }

    @Override
    public Flux<Account> findAll(WorkspaceId workspaceId, boolean includeArchived) {
        return db.sql("SELECT " + COLUMNS + " FROM accounts WHERE workspace_id = :ws AND deleted_at IS NULL"
                        + (includeArchived ? "" : " AND archived = false") + " ORDER BY created_at, lower(name)")
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> toAccount(workspaceId, row))
                .all();
    }

    @Override
    public Mono<Boolean> existsLike(Account account) {
        GenericExecuteSpec spec = db.sql("SELECT EXISTS (SELECT 1 FROM accounts WHERE workspace_id = :ws "
                        + "AND lower(name) = lower(:name) AND type = :type AND currency = :currency "
                        + "AND custom_type_id IS NOT DISTINCT FROM CAST(:customType AS uuid) "
                        + "AND deleted_at IS NULL AND id <> :id) AS found")
                .bind("ws", account.workspaceId().value())
                .bind("name", account.name())
                .bind("type", account.type().name())
                .bind("currency", account.currency().getCurrencyCode())
                .bind("id", account.id());
        return Sql.bind(spec, "customType", account.customTypeId(), UUID.class).map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class))).one();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE accounts SET deleted_at = :at, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", Sql.timestamp(at))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    private static GenericExecuteSpec bindFields(GenericExecuteSpec spec, Account account) {
        spec = spec.bind("name", account.name())
                .bind("type", account.type().name())
                .bind("currency", account.currency().getCurrencyCode())
                .bind("opening", account.openingBalance().amount())
                .bind("archived", account.archived());
        spec = Sql.bind(spec, "customType", account.customTypeId(), UUID.class);
        spec = Sql.bind(spec, "url", account.paymentUrl(), String.class);
        spec = Sql.bind(spec, "closing", account.closingDay() == null ? null : account.closingDay().shortValue(), Short.class);
        spec = Sql.bind(spec, "due", account.dueDay() == null ? null : account.dueDay().shortValue(), Short.class);
        return Sql.bind(spec, "limit", account.creditLimit() == null ? null : account.creditLimit().amount(), BigDecimal.class);
    }

    private static Account toAccount(WorkspaceId workspaceId, Row row) {
        Currency currency = Currency.getInstance(row.get("currency", String.class).strip());
        Integer closing = row.get("closing_day", Integer.class);
        Integer due = row.get("due_day", Integer.class);
        BigDecimal limit = row.get("credit_limit", BigDecimal.class);
        return new Account(
                row.get("id", UUID.class),
                workspaceId,
                row.get("name", String.class),
                AccountType.valueOf(row.get("type", String.class)),
                row.get("custom_type_id", UUID.class),
                new Money(row.get("opening_balance", BigDecimal.class), currency),
                Boolean.TRUE.equals(row.get("archived", Boolean.class)),
                row.get("payment_url", String.class),
                closing,
                due,
                limit == null ? null : new Money(limit, currency),
                row.get("main_card_id", UUID.class));
    }
}
