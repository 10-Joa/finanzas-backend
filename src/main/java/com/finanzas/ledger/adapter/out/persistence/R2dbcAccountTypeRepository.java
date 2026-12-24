package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.AccountTypeRepository;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: tipos de cuenta propios en PostgreSQL (tabla account_types). */
@Repository
class R2dbcAccountTypeRepository implements AccountTypeRepository {

    private final DatabaseClient db;

    R2dbcAccountTypeRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<CustomAccountType> save(CustomAccountType type) {
        return db.sql("INSERT INTO account_types (id, workspace_id, name) VALUES (:id, :ws, :name)")
                .bind("id", type.id()).bind("ws", type.workspaceId().value()).bind("name", type.name())
                .fetch().rowsUpdated().thenReturn(type);
    }

    @Override
    public Mono<CustomAccountType> update(CustomAccountType type) {
        return db.sql("UPDATE account_types SET name = :name WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("name", type.name()).bind("id", type.id()).bind("ws", type.workspaceId().value())
                .fetch().rowsUpdated().thenReturn(type);
    }

    @Override
    public Flux<CustomAccountType> findAll(WorkspaceId workspaceId) {
        return db.sql("SELECT id, name FROM account_types WHERE workspace_id = :ws AND deleted_at IS NULL ORDER BY lower(name)")
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> new CustomAccountType(row.get("id", UUID.class), workspaceId, row.get("name", String.class)))
                .all();
    }

    @Override
    public Mono<CustomAccountType> findByIdForShare(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, " FOR SHARE");
    }

    @Override
    public Mono<CustomAccountType> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, " FOR UPDATE");
    }

    private Mono<CustomAccountType> find(WorkspaceId workspaceId, UUID id, String lock) {
        return db.sql("SELECT name FROM account_types WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL" + lock)
                .bind("id", id).bind("ws", workspaceId.value())
                .map((row, metadata) -> new CustomAccountType(id, workspaceId, row.get("name", String.class)))
                .one();
    }

    @Override
    public Mono<Boolean> existsLike(CustomAccountType type) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM account_types WHERE workspace_id = :ws AND lower(name) = lower(:name) "
                        + "AND deleted_at IS NULL AND id <> :id) AS found")
                .bind("ws", type.workspaceId().value()).bind("name", type.name()).bind("id", type.id())
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class))).one();
    }

    @Override
    public Mono<Boolean> isInUse(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM accounts WHERE workspace_id = :ws AND custom_type_id = :id "
                        + "AND deleted_at IS NULL) AS found")
                .bind("ws", workspaceId.value()).bind("id", id)
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class))).one();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE account_types SET deleted_at = :at WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", Sql.timestamp(at)).bind("id", id).bind("ws", workspaceId.value())
                .fetch().rowsUpdated().then();
    }
}
