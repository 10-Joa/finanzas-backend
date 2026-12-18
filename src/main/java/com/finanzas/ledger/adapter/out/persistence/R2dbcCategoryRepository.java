package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: categorías en PostgreSQL (tabla categories). Toda sentencia lleva workspace_id; un borrado lógico no existe. */
@Repository
class R2dbcCategoryRepository implements CategoryRepository {

    private static final String COLUMNS = "id, parent_id, name, kind, archived";

    private final DatabaseClient db;

    R2dbcCategoryRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Category> save(Category category) {
        GenericExecuteSpec spec = db.sql("INSERT INTO categories (id, workspace_id, parent_id, name, kind, archived) "
                        + "VALUES (:id, :ws, :parent, :name, :kind, :archived)")
                .bind("id", category.id())
                .bind("ws", category.workspaceId().value())
                .bind("name", category.name())
                .bind("kind", category.kind().name())
                .bind("archived", category.archived());
        return Sql.bind(spec, "parent", category.parentId(), UUID.class).fetch().rowsUpdated().thenReturn(category);
    }

    @Override
    public Mono<Category> update(Category category) {
        GenericExecuteSpec spec = db.sql("UPDATE categories SET parent_id = :parent, name = :name, kind = :kind, "
                        + "archived = :archived, updated_at = now() "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("id", category.id())
                .bind("ws", category.workspaceId().value())
                .bind("name", category.name())
                .bind("kind", category.kind().name())
                .bind("archived", category.archived());
        return Sql.bind(spec, "parent", category.parentId(), UUID.class).fetch().rowsUpdated().thenReturn(category);
    }

    @Override
    public Mono<Category> findById(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT " + COLUMNS + " FROM categories WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> toCategory(workspaceId, row))
                .one();
    }

    @Override
    public Flux<Category> findAll(WorkspaceId workspaceId, CategoryKind kind) {
        GenericExecuteSpec spec = db.sql("SELECT " + COLUMNS + " FROM categories WHERE workspace_id = :ws AND deleted_at IS NULL"
                        + (kind == null ? "" : " AND kind = :kind") + " ORDER BY kind DESC, created_at, lower(name)")
                .bind("ws", workspaceId.value());
        if (kind != null) {
            spec = spec.bind("kind", kind.name());
        }
        return spec.map((row, metadata) -> toCategory(workspaceId, row)).all();
    }

    @Override
    public Flux<Category> findChildren(WorkspaceId workspaceId, UUID parentId) {
        return db.sql("SELECT " + COLUMNS + " FROM categories WHERE workspace_id = :ws AND parent_id = :parent "
                        + "AND deleted_at IS NULL ORDER BY created_at, lower(name)")
                .bind("ws", workspaceId.value())
                .bind("parent", parentId)
                .map((row, metadata) -> toCategory(workspaceId, row))
                .all();
    }

    @Override
    public Mono<Boolean> existsByName(WorkspaceId workspaceId, CategoryKind kind, String name, UUID parentId, UUID excludeId) {
        GenericExecuteSpec spec = db.sql("SELECT EXISTS (SELECT 1 FROM categories WHERE workspace_id = :ws AND kind = :kind "
                        + "AND lower(name) = lower(:name) AND deleted_at IS NULL"
                        + (parentId == null ? " AND parent_id IS NULL" : " AND parent_id = :parent")
                        + (excludeId == null ? "" : " AND id <> :exclude") + ") AS found")
                .bind("ws", workspaceId.value())
                .bind("kind", kind.name())
                .bind("name", name);
        if (parentId != null) {
            spec = spec.bind("parent", parentId);
        }
        if (excludeId != null) {
            spec = spec.bind("exclude", excludeId);
        }
        return spec.map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class))).one();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE categories SET deleted_at = :at, updated_at = now() "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", Sql.timestamp(at))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Boolean> hasAny(WorkspaceId workspaceId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM categories WHERE workspace_id = :ws) AS found")
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    /** ON CONFLICT DO NOTHING: si otro proceso sembró a la vez, el índice único ignora lo repetido. */
    @Override
    public Mono<Void> saveDefaults(WorkspaceId workspaceId, List<Category> categories, Instant firstCreatedAt) {
        Mono<Void> chain = Mono.empty();
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            chain = chain.then(db.sql("INSERT INTO categories (id, workspace_id, name, kind, created_at) "
                            + "VALUES (:id, :ws, :name, :kind, :created) ON CONFLICT DO NOTHING")
                    .bind("id", category.id())
                    .bind("ws", workspaceId.value())
                    .bind("name", category.name())
                    .bind("kind", category.kind().name())
                    .bind("created", Sql.timestamp(firstCreatedAt.plusMillis(i)))
                    .fetch().rowsUpdated()
                    .then());
        }
        return chain;
    }

    /** Lectura mínima (solo el id) de la tabla workspaces del módulo identity, para rellenar los espacios anteriores a este módulo. */
    @Override
    public Flux<WorkspaceId> findWorkspacesWithoutCategories() {
        return db.sql("SELECT w.id FROM workspaces w WHERE w.deleted_at IS NULL "
                        + "AND NOT EXISTS (SELECT 1 FROM categories c WHERE c.workspace_id = w.id)")
                .map((row, metadata) -> new WorkspaceId(row.get("id", UUID.class)))
                .all();
    }

    private static Category toCategory(WorkspaceId workspaceId, Row row) {
        return new Category(
                row.get("id", UUID.class),
                workspaceId,
                row.get("parent_id", UUID.class),
                row.get("name", String.class),
                CategoryKind.valueOf(row.get("kind", String.class)),
                Boolean.TRUE.equals(row.get("archived", Boolean.class)));
    }
}
