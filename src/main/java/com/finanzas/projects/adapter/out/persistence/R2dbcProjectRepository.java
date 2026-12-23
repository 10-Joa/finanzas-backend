package com.finanzas.projects.adapter.out.persistence;

import com.finanzas.projects.application.port.out.ProjectRepository;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.projects.domain.ProjectStatus;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: proyectos, áreas y trabajos en PostgreSQL. Toda sentencia lleva workspace_id. */
@Repository
class R2dbcProjectRepository implements ProjectRepository {

    private static final String SELECT = "SELECT id, workspace_id, name, status, budget_total, location, responsible, "
            + "start_date, end_date, note FROM projects WHERE workspace_id = :ws AND deleted_at IS NULL ";

    private final DatabaseClient db;

    R2dbcProjectRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Project> save(Project p) {
        return bindFields(db.sql("INSERT INTO projects (id, workspace_id, name, status, budget_total, location, responsible, "
                + "start_date, end_date, note) VALUES (:id, :ws, :name, :status, :budget, :location, :responsible, :start, "
                + ":end, :note)"), p).fetch().rowsUpdated().thenReturn(p);
    }

    @Override
    public Mono<Project> update(Project p) {
        return bindFields(db.sql("UPDATE projects SET name = :name, status = :status, budget_total = :budget, "
                + "location = :location, responsible = :responsible, start_date = :start, end_date = :end, note = :note, "
                + "updated_at = now(), version = version + 1 WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL"), p)
                .fetch().rowsUpdated().thenReturn(p);
    }

    @Override
    public Flux<Project> findAll(WorkspaceId workspaceId, ProjectStatus status) {
        GenericExecuteSpec spec = db.sql(SELECT + (status == null ? "" : "AND status = :status ") + "ORDER BY created_at, id")
                .bind("ws", workspaceId.value());
        return (status == null ? spec : spec.bind("status", status.name())).map(R2dbcProjectRepository::toProject).all();
    }

    @Override
    public Mono<Project> findById(WorkspaceId workspaceId, UUID id) {
        return findOne(workspaceId, id, "");
    }

    @Override
    public Mono<Project> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findOne(workspaceId, id, "FOR UPDATE");
    }

    private Mono<Project> findOne(WorkspaceId workspaceId, UUID id, String lock) {
        return db.sql(SELECT + "AND id = :id " + lock)
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(R2dbcProjectRepository::toProject)
                .one();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return markDeleted("UPDATE projects SET deleted_at = :at, updated_at = now(), version = version + 1 "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL", workspaceId, id, at);
    }

    @Override
    public Flux<ProjectArea> findAreas(WorkspaceId workspaceId, UUID projectId) {
        return db.sql("SELECT id, project_id, name, sort_order FROM project_areas WHERE workspace_id = :ws "
                        + "AND project_id = :project AND deleted_at IS NULL ORDER BY sort_order, created_at, id")
                .bind("ws", workspaceId.value())
                .bind("project", projectId)
                .map(row -> new ProjectArea(row.get("id", UUID.class), row.get("project_id", UUID.class),
                        row.get("name", String.class), row.get("sort_order", Integer.class)))
                .all();
    }

    @Override
    public Mono<ProjectArea> saveArea(WorkspaceId workspaceId, ProjectArea area) {
        return db.sql("INSERT INTO project_areas (id, workspace_id, project_id, name, sort_order) "
                        + "VALUES (:id, :ws, :project, :name, :sort)")
                .bind("id", area.id())
                .bind("ws", workspaceId.value())
                .bind("project", area.projectId())
                .bind("name", area.name())
                .bind("sort", area.sortOrder())
                .fetch().rowsUpdated().thenReturn(area);
    }

    @Override
    public Mono<ProjectArea> updateArea(WorkspaceId workspaceId, ProjectArea area) {
        return db.sql("UPDATE project_areas SET name = :name, sort_order = :sort, updated_at = now() "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("name", area.name())
                .bind("sort", area.sortOrder())
                .bind("id", area.id())
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated().thenReturn(area);
    }

    @Override
    public Mono<Void> markAreaDeleted(WorkspaceId workspaceId, UUID areaId, Instant at) {
        return markDeleted("UPDATE project_areas SET deleted_at = :at, updated_at = now() "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL", workspaceId, areaId, at);
    }

    @Override
    public Flux<ProjectItem> findItems(WorkspaceId workspaceId, UUID projectId) {
        return db.sql("SELECT id, project_id, area_id, name, budget_amount, start_date, end_date, sort_order "
                        + "FROM project_items WHERE workspace_id = :ws AND project_id = :project AND deleted_at IS NULL "
                        + "ORDER BY sort_order, created_at, id")
                .bind("ws", workspaceId.value())
                .bind("project", projectId)
                .map(row -> new ProjectItem(row.get("id", UUID.class), row.get("project_id", UUID.class),
                        row.get("area_id", UUID.class), row.get("name", String.class),
                        row.get("budget_amount", BigDecimal.class), row.get("start_date", LocalDate.class),
                        row.get("end_date", LocalDate.class), row.get("sort_order", Integer.class)))
                .all();
    }

    @Override
    public Mono<ProjectItem> saveItem(WorkspaceId workspaceId, ProjectItem item) {
        return bindItem(db.sql("INSERT INTO project_items (id, workspace_id, project_id, area_id, name, budget_amount, "
                + "start_date, end_date, sort_order) VALUES (:id, :ws, :project, :area, :name, :budget, :start, :end, :sort)")
                .bind("project", item.projectId()), workspaceId, item).fetch().rowsUpdated().thenReturn(item);
    }

    @Override
    public Mono<ProjectItem> updateItem(WorkspaceId workspaceId, ProjectItem item) {
        return bindItem(db.sql("UPDATE project_items SET area_id = :area, name = :name, budget_amount = :budget, "
                + "start_date = :start, end_date = :end, sort_order = :sort, updated_at = now() "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL"), workspaceId, item)
                .fetch().rowsUpdated().thenReturn(item);
    }

    @Override
    public Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at) {
        return markDeleted("UPDATE project_items SET deleted_at = :at, updated_at = now() "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL", workspaceId, itemId, at);
    }

    private Mono<Void> markDeleted(String sql, WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql(sql)
                .bind("at", at.atOffset(ZoneOffset.UTC))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    private static GenericExecuteSpec bindFields(GenericExecuteSpec spec, Project p) {
        spec = spec.bind("id", p.id())
                .bind("ws", p.workspaceId().value())
                .bind("name", p.name())
                .bind("status", p.status().name());
        spec = bind(spec, "budget", p.budgetTotal(), BigDecimal.class);
        spec = bind(spec, "location", p.location(), String.class);
        spec = bind(spec, "responsible", p.responsible(), String.class);
        spec = bind(spec, "start", p.startDate(), LocalDate.class);
        spec = bind(spec, "end", p.endDate(), LocalDate.class);
        return bind(spec, "note", p.note(), String.class);
    }

    private static GenericExecuteSpec bindItem(GenericExecuteSpec spec, WorkspaceId workspaceId, ProjectItem item) {
        spec = spec.bind("id", item.id())
                .bind("ws", workspaceId.value())
                .bind("name", item.name())
                .bind("budget", item.budgetAmount())
                .bind("sort", item.sortOrder());
        spec = bind(spec, "area", item.areaId(), UUID.class);
        spec = bind(spec, "start", item.startDate(), LocalDate.class);
        return bind(spec, "end", item.endDate(), LocalDate.class);
    }

    private static <T> GenericExecuteSpec bind(GenericExecuteSpec spec, String name, T value, Class<T> type) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    private static Project toProject(Readable row) {
        return new Project(row.get("id", UUID.class), new WorkspaceId(row.get("workspace_id", UUID.class)),
                row.get("name", String.class), ProjectStatus.valueOf(row.get("status", String.class)),
                row.get("budget_total", BigDecimal.class), row.get("location", String.class),
                row.get("responsible", String.class), row.get("start_date", LocalDate.class),
                row.get("end_date", LocalDate.class), row.get("note", String.class));
    }
}
