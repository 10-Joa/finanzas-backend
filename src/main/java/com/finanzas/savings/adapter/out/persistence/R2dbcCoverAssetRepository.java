package com.finanzas.savings.adapter.out.persistence;

import com.finanzas.savings.application.port.out.CoverAssetRepository;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: fotos en PostgreSQL. {@code assets} lleva los datos y {@code asset_contents} los bytes, aparte para
 * que solo se lean al pedir la foto. Toda sentencia lleva workspace_id.
 */
@Repository
class R2dbcCoverAssetRepository implements CoverAssetRepository {

    private final DatabaseClient db;

    R2dbcCoverAssetRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<CoverAsset> findCover(WorkspaceId workspaceId, UUID goalId) {
        return db.sql("SELECT a.id, a.mime, c.content FROM savings_goals g "
                        + "JOIN assets a ON a.id = g.cover_asset_id AND a.workspace_id = g.workspace_id "
                        + "JOIN asset_contents c ON c.asset_id = a.id AND c.workspace_id = a.workspace_id "
                        + "WHERE g.id = :goal AND g.workspace_id = :ws AND g.deleted_at IS NULL")
                .bind("goal", goalId)
                .bind("ws", workspaceId.value())
                .map(row -> new CoverAsset(row.get("id", UUID.class), row.get("mime", String.class), row.get("content", byte[].class)))
                .one();
    }

    @Override
    public Mono<Long> sizeOfOthers(SavingsGoal goal) {
        return db.sql("SELECT pg_advisory_xact_lock(hashtext('fotos'), hashtext(:ws))").bind("ws", goal.workspaceId().value().toString())
                .fetch().rowsUpdated()
                .then(db.sql("SELECT coalesce(sum(a.size_bytes), 0)::bigint AS n FROM assets a WHERE a.workspace_id = :ws "
                                + "AND NOT EXISTS (SELECT 1 FROM savings_goals g WHERE g.id = :goal AND g.cover_asset_id = a.id)")
                        .bind("ws", goal.workspaceId().value()).bind("goal", goal.id())
                        .map(row -> row.get("n", Long.class)).one());
    }

    @Override
    public Mono<Void> replace(SavingsGoal goal, CoverAsset cover) {
        UUID ws = goal.workspaceId().value();
        Mono<Long> asset = db.sql("INSERT INTO assets (id, workspace_id, kind, mime, size_bytes) "
                        + "VALUES (:id, :ws, 'GOAL_COVER', :mime, :size)")
                .bind("id", cover.id())
                .bind("ws", ws)
                .bind("mime", cover.mime())
                .bind("size", (long) cover.content().length)
                .fetch().rowsUpdated();
        Mono<Long> content = db.sql("INSERT INTO asset_contents (asset_id, workspace_id, content) VALUES (:id, :ws, :content)")
                .bind("id", cover.id())
                .bind("ws", ws)
                .bind("content", cover.content())
                .fetch().rowsUpdated();
        Mono<Long> link = db.sql("UPDATE savings_goals SET cover_asset_id = :cover, updated_at = now(), version = version + 1 "
                        + "WHERE id = :goal AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("cover", cover.id())
                .bind("goal", goal.id())
                .bind("ws", ws)
                .fetch().rowsUpdated();
        return asset.then(content).then(link).then(goal.coverAssetId() == null ? Mono.empty() : deleteAsset(goal)).then();
    }

    @Override
    public Mono<Void> remove(SavingsGoal goal) {
        return db.sql("UPDATE savings_goals SET cover_asset_id = NULL, updated_at = now(), version = version + 1 "
                        + "WHERE id = :goal AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("goal", goal.id())
                .bind("ws", goal.workspaceId().value())
                .fetch().rowsUpdated()
                .then(deleteAsset(goal)).then();
    }

    /** Los bytes se van con ella (ON DELETE CASCADE). */
    private Mono<Long> deleteAsset(SavingsGoal goal) {
        return db.sql("DELETE FROM assets WHERE id = :id AND workspace_id = :ws")
                .bind("id", goal.coverAssetId())
                .bind("ws", goal.workspaceId().value())
                .fetch().rowsUpdated();
    }
}
