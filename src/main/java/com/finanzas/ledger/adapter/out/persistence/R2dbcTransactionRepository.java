package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.TransactionRepository;
import com.finanzas.ledger.domain.Idempotency;
import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.ledger.domain.TransactionCursor;
import com.finanzas.ledger.domain.TransactionFilter;
import com.finanzas.ledger.domain.TransactionStatus;
import com.finanzas.ledger.domain.TransactionType;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: movimientos en PostgreSQL (tabla transactions). Toda sentencia lleva workspace_id. La tabla no
 * guarda la moneda: se lee de la cuenta de origen y de la de destino (que se unen aunque estén borradas).
 */
@Repository
class R2dbcTransactionRepository implements TransactionRepository {

    private static final String SELECT = "SELECT t.id, t.date, t.type, t.status, t.amount, a.currency AS currency, "
            + "t.account_id, t.to_account_id, t.to_amount, ta.currency AS to_currency, t.exchange_rate, t.amount_base, "
            + "t.category_id, t.note, t.project_id, t.project_item_id, t.created_by, t.created_at, t.version, "
            + "t.idempotency_key, t.metadata->>'idemHash' AS idem_hash "
            + "FROM transactions t "
            + "JOIN accounts a ON a.id = t.account_id AND a.workspace_id = t.workspace_id "
            + "LEFT JOIN accounts ta ON ta.id = t.to_account_id AND ta.workspace_id = t.workspace_id ";

    private final DatabaseClient db;

    R2dbcTransactionRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Transaction> save(Transaction t) {
        GenericExecuteSpec spec = db.sql("INSERT INTO transactions (id, workspace_id, date, type, status, amount, account_id, "
                        + "to_account_id, to_amount, exchange_rate, amount_base, category_id, note, project_id, project_item_id, "
                        + "idempotency_key, metadata, created_by, created_at) "
                        + "VALUES (:id, :ws, :date, :type, :status, :amount, :account, :toAccount, :toAmount, :rate, :amountBase, "
                        + ":category, :note, :project, :item, :key, "
                        + "CASE WHEN CAST(:hash AS text) IS NULL THEN '{}'::jsonb ELSE jsonb_build_object('idemHash', CAST(:hash2 AS text)) END, "
                        + ":createdBy, :createdAt)")
                .bind("id", t.id())
                .bind("ws", t.workspaceId().value())
                .bind("createdBy", t.createdBy().value())
                .bind("createdAt", Sql.timestamp(t.createdAt()));
        spec = bindFields(spec, t);
        spec = Sql.bind(spec, "key", t.idempotency() == null ? null : t.idempotency().key(), String.class);
        String hash = t.idempotency() == null ? null : t.idempotency().requestHash();
        spec = Sql.bind(spec, "hash", hash, String.class);
        spec = Sql.bind(spec, "hash2", hash, String.class);
        return spec.fetch().rowsUpdated().thenReturn(t);
    }

    @Override
    public Mono<Transaction> update(Transaction t) {
        GenericExecuteSpec spec = db.sql("UPDATE transactions SET date = :date, type = :type, status = :status, amount = :amount, "
                        + "account_id = :account, to_account_id = :toAccount, to_amount = :toAmount, exchange_rate = :rate, "
                        + "amount_base = :amountBase, category_id = :category, note = :note, project_id = :project, "
                        + "project_item_id = :item, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("id", t.id())
                .bind("ws", t.workspaceId().value());
        return bindFields(spec, t).fetch().rowsUpdated().thenReturn(t);
    }

    @Override
    public Mono<Transaction> findById(WorkspaceId workspaceId, UUID id) {
        return db.sql(SELECT + "WHERE t.workspace_id = :ws AND t.id = :id AND t.deleted_at IS NULL")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map((row, metadata) -> toTransaction(workspaceId, row))
                .one();
    }

    /** Primero el bloqueo y después la lectura: así se leen los datos que dejó quien lo tenía reservado. */
    @Override
    public Mono<Transaction> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return lock(workspaceId, id).then(Mono.defer(() -> findById(workspaceId, id)));
    }

    private Mono<Void> lock(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT id FROM transactions WHERE workspace_id = :ws AND id = :id FOR UPDATE")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .fetch().first().then();
    }

    @Override
    public Mono<Transaction> findByIdempotencyKey(WorkspaceId workspaceId, String key) {
        return db.sql(SELECT + "WHERE t.workspace_id = :ws AND t.idempotency_key = :key")
                .bind("ws", workspaceId.value())
                .bind("key", key)
                .map((row, metadata) -> toTransaction(workspaceId, row))
                .one();
    }

    @Override
    public Flux<UUID> findPlannedIds(WorkspaceId workspaceId, String keyPrefix) {
        return db.sql("SELECT id FROM transactions WHERE workspace_id = :ws AND status = 'PLANNED' AND deleted_at IS NULL "
                        + "AND starts_with(idempotency_key, :prefix) ORDER BY id")
                .bind("ws", workspaceId.value())
                .bind("prefix", keyPrefix)
                .map((row, metadata) -> row.get("id", UUID.class))
                .all();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE transactions SET deleted_at = :at, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", Sql.timestamp(at))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> markAllDeleted(WorkspaceId workspaceId, List<UUID> ids, Instant at) {
        return db.sql("UPDATE transactions SET deleted_at = :at, updated_at = now(), version = version + 1 "
                        + "WHERE id = ANY(:ids) AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", Sql.timestamp(at))
                .bind("ids", ids.toArray(UUID[]::new))
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Transaction> findDeleted(WorkspaceId workspaceId, UUID id) {
        return lock(workspaceId, id).then(Mono.defer(() -> db.sql(SELECT + "WHERE t.workspace_id = :ws AND t.id = :id AND t.deleted_at IS NOT NULL")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map((row, metadata) -> toTransaction(workspaceId, row))
                .one()));
    }

    @Override
    public Mono<Void> restore(WorkspaceId workspaceId, UUID id) {
        return db.sql("UPDATE transactions SET deleted_at = NULL, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NOT NULL")
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Flux<Transaction> findAllOfAccount(WorkspaceId workspaceId, UUID accountId) {
        return db.sql(SELECT + "WHERE t.workspace_id = :ws AND (t.account_id = :from OR t.to_account_id = :to) "
                        + "AND t.deleted_at IS NULL ORDER BY t.date, t.created_at, t.id")
                .bind("ws", workspaceId.value())
                .bind("from", accountId)
                .bind("to", accountId)
                .map((row, metadata) -> toTransaction(workspaceId, row))
                .all();
    }

    @Override
    public Flux<MovementKey> findKeys(WorkspaceId workspaceId, LocalDate from, LocalDate to) {
        return db.sql("SELECT date, amount, note FROM transactions "
                        + "WHERE workspace_id = :ws AND deleted_at IS NULL AND date BETWEEN :from AND :to")
                .bind("ws", workspaceId.value())
                .bind("from", from)
                .bind("to", to)
                .map(row -> new MovementKey(row.get("date", LocalDate.class), row.get("amount", BigDecimal.class), row.get("note", String.class)))
                .all();
    }

    /** Filtros opcionales y paginación por cursor (keyset): estable aunque se inserten movimientos mientras se pagina. */
    @Override
    public Flux<Transaction> findPage(WorkspaceId workspaceId, TransactionFilter f, TransactionCursor after, int limit) {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE t.workspace_id = :ws AND t.deleted_at IS NULL");
        if (f.from() != null) {
            sql.append(" AND t.date >= :from");
        }
        if (f.to() != null) {
            sql.append(" AND t.date <= :to");
        }
        if (f.accountId() != null) {
            sql.append(" AND (t.account_id = ANY(:accounts) OR t.to_account_id = ANY(:accounts2))");
        }
        if (f.categoryId() != null) {
            sql.append(" AND t.category_id = :category");
        }
        if (f.projectId() != null) {
            sql.append(" AND t.project_id = :project");
        }
        if (f.type() != null) {
            sql.append(" AND t.type = :type");
        }
        if (f.status() != null) {
            sql.append(" AND t.status = :status");
        }
        if (after != null) {
            sql.append(" AND (t.date, t.created_at, t.id) < (:cDate, :cCreated, :cId)");
        }
        sql.append(" ORDER BY t.date DESC, t.created_at DESC, t.id DESC LIMIT :limit");

        GenericExecuteSpec spec = db.sql(sql.toString()).bind("ws", workspaceId.value()).bind("limit", limit);
        if (f.from() != null) {
            spec = spec.bind("from", f.from());
        }
        if (f.to() != null) {
            spec = spec.bind("to", f.to());
        }
        if (f.accountId() != null) {
            UUID[] accounts = f.extraAccountId() == null ? new UUID[] {f.accountId()} : new UUID[] {f.accountId(), f.extraAccountId()};
            spec = spec.bind("accounts", accounts).bind("accounts2", accounts);
        }
        if (f.categoryId() != null) {
            spec = spec.bind("category", f.categoryId());
        }
        if (f.projectId() != null) {
            spec = spec.bind("project", f.projectId());
        }
        if (f.type() != null) {
            spec = spec.bind("type", f.type().name());
        }
        if (f.status() != null) {
            spec = spec.bind("status", f.status().name());
        }
        if (after != null) {
            spec = spec.bind("cDate", after.date()).bind("cCreated", Sql.timestamp(after.createdAt())).bind("cId", after.id());
        }
        return spec.map((row, metadata) -> toTransaction(workspaceId, row)).all();
    }

    private static GenericExecuteSpec bindFields(GenericExecuteSpec spec, Transaction t) {
        spec = spec.bind("date", t.date())
                .bind("type", t.type().name())
                .bind("status", t.status().name())
                .bind("amount", t.amount().amount())
                .bind("account", t.accountId());
        spec = Sql.bind(spec, "toAccount", t.toAccountId(), UUID.class);
        spec = Sql.bind(spec, "toAmount", t.toAmount() == null ? null : t.toAmount().amount(), BigDecimal.class);
        spec = Sql.bind(spec, "rate", t.exchangeRate(), BigDecimal.class);
        spec = Sql.bind(spec, "amountBase", t.amountBase(), BigDecimal.class);
        spec = Sql.bind(spec, "category", t.categoryId(), UUID.class);
        spec = Sql.bind(spec, "note", t.note(), String.class);
        spec = Sql.bind(spec, "project", t.projectId(), UUID.class);
        return Sql.bind(spec, "item", t.projectItemId(), UUID.class);
    }

    private static Transaction toTransaction(WorkspaceId workspaceId, Row row) {
        Currency currency = Currency.getInstance(row.get("currency", String.class).strip());
        String toCurrencyCode = row.get("to_currency", String.class);
        BigDecimal toAmount = row.get("to_amount", BigDecimal.class);
        String key = row.get("idempotency_key", String.class);
        String hash = row.get("idem_hash", String.class);
        return new Transaction(
                row.get("id", UUID.class),
                workspaceId,
                row.get("date", LocalDate.class),
                TransactionType.valueOf(row.get("type", String.class)),
                TransactionStatus.valueOf(row.get("status", String.class)),
                new Money(row.get("amount", BigDecimal.class), currency),
                row.get("account_id", UUID.class),
                row.get("to_account_id", UUID.class),
                toAmount == null || toCurrencyCode == null ? null
                        : new Money(toAmount, Currency.getInstance(toCurrencyCode.strip())),
                row.get("exchange_rate", BigDecimal.class),
                row.get("amount_base", BigDecimal.class),
                row.get("category_id", UUID.class),
                row.get("note", String.class),
                row.get("project_id", UUID.class),
                row.get("project_item_id", UUID.class),
                new UserId(row.get("created_by", UUID.class)),
                Sql.instant(row.get("created_at", OffsetDateTime.class)),
                row.get("version", Integer.class),
                key == null ? null : new Idempotency(key, hash == null ? "" : hash));
    }
}
