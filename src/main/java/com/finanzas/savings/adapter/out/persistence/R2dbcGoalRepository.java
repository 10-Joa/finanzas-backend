package com.finanzas.savings.adapter.out.persistence;

import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.DatePrecision;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.GoalProfile;
import com.finanzas.savings.domain.GoalStatus;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: metas, lugares y rubros en PostgreSQL. Toda sentencia lleva workspace_id. */
@Repository
class R2dbcGoalRepository implements GoalRepository {

    /** Con la suma de sus rubros y de sus aportes, que no se guardan. */
    private static final String SELECT = "SELECT g.id, g.workspace_id, g.name, g.status, g.target_amount, g.currency, "
            + "g.target_date, g.date_precision, g.planned_monthly, g.expected_return_rate, g.linked_account_id, g.priority, "
            + "g.destination, g.duration_label, g.motivation_quote, g.notes, g.achieved_at, g.cover_asset_id, "
            + "(SELECT COALESCE(SUM(i.amount), 0) FROM goal_items i WHERE i.goal_id = g.id "
            + "AND i.workspace_id = g.workspace_id AND i.deleted_at IS NULL) AS items_total, "
            + "(SELECT COALESCE(SUM(c.amount), 0) FROM savings_contributions c WHERE c.goal_id = g.id "
            + "AND c.workspace_id = g.workspace_id AND c.deleted_at IS NULL) AS saved "
            + "FROM savings_goals g WHERE g.workspace_id = :ws AND g.deleted_at IS NULL ";

    private final DatabaseClient db;

    R2dbcGoalRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<SavingsGoal> save(SavingsGoal g) {
        return bindFields(db.sql("INSERT INTO savings_goals (id, workspace_id, name, status, target_amount, currency, target_date, "
                + "date_precision, planned_monthly, expected_return_rate, linked_account_id, priority, destination, "
                + "duration_label, motivation_quote, notes, achieved_at) VALUES (:id, :ws, :name, :status, :target, :currency, "
                + ":date, :precision, :monthly, :rate, :account, :priority, :destination, :duration, :quote, :notes, :achieved)"), g)
                .fetch().rowsUpdated().thenReturn(g);
    }

    @Override
    public Mono<SavingsGoal> update(SavingsGoal g) {
        return bindFields(db.sql("UPDATE savings_goals SET name = :name, status = :status, target_amount = :target, "
                + "currency = :currency, target_date = :date, date_precision = :precision, planned_monthly = :monthly, "
                + "expected_return_rate = :rate, linked_account_id = :account, priority = :priority, destination = :destination, "
                + "duration_label = :duration, motivation_quote = :quote, notes = :notes, achieved_at = :achieved, "
                + "updated_at = now(), version = version + 1 WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL"), g)
                .fetch().rowsUpdated().thenReturn(g);
    }

    @Override
    public Flux<SavingsGoal> findAll(WorkspaceId workspaceId, GoalStatus status) {
        GenericExecuteSpec spec = db.sql(SELECT + (status == null ? "" : "AND g.status = :status ")
                        + "ORDER BY (g.priority = 0), g.priority, g.created_at, g.id")
                .bind("ws", workspaceId.value());
        return (status == null ? spec : spec.bind("status", status.name())).map(R2dbcGoalRepository::toGoal).all();
    }

    @Override
    public Mono<SavingsGoal> findById(WorkspaceId workspaceId, UUID id) {
        return db.sql(SELECT + "AND g.id = :id")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(R2dbcGoalRepository::toGoal)
                .one();
    }

    /** Las sumas se leen DESPUÉS de obtener el bloqueo, en otra sentencia: así incluyen lo que guardó quien iba delante. */
    @Override
    public Mono<SavingsGoal> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT id FROM savings_goals WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL FOR UPDATE")
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .map(row -> row.get("id", UUID.class))
                .one()
                .flatMap(locked -> findById(workspaceId, id));
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return markDeleted("UPDATE savings_goals SET deleted_at = :at, updated_at = now(), version = version + 1 "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL", workspaceId, id, at);
    }

    @Override
    public Mono<Boolean> existsOpenWithAccount(WorkspaceId workspaceId, UUID accountId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM savings_goals WHERE workspace_id = :ws AND linked_account_id = :account "
                        + "AND status IN ('IDEA', 'ACTIVE', 'PAUSED') AND deleted_at IS NULL) AS found")
                .bind("ws", workspaceId.value())
                .bind("account", accountId)
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    @Override
    public Flux<GoalPlace> findPlaces(WorkspaceId workspaceId, UUID goalId) {
        return db.sql("SELECT id, goal_id, name, note, estimated_cost, visited, sort_order FROM goal_places "
                        + "WHERE workspace_id = :ws AND goal_id = :goal AND deleted_at IS NULL ORDER BY sort_order, created_at, id")
                .bind("ws", workspaceId.value())
                .bind("goal", goalId)
                .map(row -> new GoalPlace(row.get("id", UUID.class), row.get("goal_id", UUID.class), row.get("name", String.class),
                        row.get("note", String.class), row.get("estimated_cost", BigDecimal.class),
                        row.get("visited", Boolean.class), row.get("sort_order", Integer.class)))
                .all();
    }

    @Override
    public Mono<GoalPlace> savePlace(WorkspaceId workspaceId, GoalPlace p) {
        return bindPlace(db.sql("INSERT INTO goal_places (id, workspace_id, goal_id, name, note, estimated_cost, visited, "
                + "sort_order) VALUES (:id, :ws, :goal, :name, :note, :cost, :visited, :sort)")
                .bind("goal", p.goalId()), workspaceId, p).fetch().rowsUpdated().thenReturn(p);
    }

    @Override
    public Mono<GoalPlace> updatePlace(WorkspaceId workspaceId, GoalPlace p) {
        return bindPlace(db.sql("UPDATE goal_places SET name = :name, note = :note, estimated_cost = :cost, visited = :visited, "
                + "sort_order = :sort, updated_at = now() WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL"),
                workspaceId, p).fetch().rowsUpdated().thenReturn(p);
    }

    @Override
    public Mono<Void> markPlaceDeleted(WorkspaceId workspaceId, UUID placeId, Instant at) {
        return markDeleted("UPDATE goal_places SET deleted_at = :at, updated_at = now() "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL", workspaceId, placeId, at);
    }

    @Override
    public Flux<GoalItem> findItems(WorkspaceId workspaceId, UUID goalId) {
        return db.sql("SELECT id, goal_id, name, amount, sort_order FROM goal_items WHERE workspace_id = :ws "
                        + "AND goal_id = :goal AND deleted_at IS NULL ORDER BY sort_order, created_at, id")
                .bind("ws", workspaceId.value())
                .bind("goal", goalId)
                .map(row -> new GoalItem(row.get("id", UUID.class), row.get("goal_id", UUID.class), row.get("name", String.class),
                        row.get("amount", BigDecimal.class), row.get("sort_order", Integer.class)))
                .all();
    }

    @Override
    public Mono<GoalItem> saveItem(WorkspaceId workspaceId, GoalItem i) {
        return db.sql("INSERT INTO goal_items (id, workspace_id, goal_id, name, amount, sort_order) "
                        + "VALUES (:id, :ws, :goal, :name, :amount, :sort)")
                .bind("id", i.id())
                .bind("ws", workspaceId.value())
                .bind("goal", i.goalId())
                .bind("name", i.name())
                .bind("amount", i.amount())
                .bind("sort", i.sortOrder())
                .fetch().rowsUpdated().thenReturn(i);
    }

    @Override
    public Mono<GoalItem> updateItem(WorkspaceId workspaceId, GoalItem i) {
        return db.sql("UPDATE goal_items SET name = :name, amount = :amount, sort_order = :sort, updated_at = now() "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("name", i.name())
                .bind("amount", i.amount())
                .bind("sort", i.sortOrder())
                .bind("id", i.id())
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated().thenReturn(i);
    }

    @Override
    public Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at) {
        return markDeleted("UPDATE goal_items SET deleted_at = :at, updated_at = now() "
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

    private static GenericExecuteSpec bindFields(GenericExecuteSpec spec, SavingsGoal g) {
        spec = spec.bind("id", g.id())
                .bind("ws", g.workspaceId().value())
                .bind("name", g.name())
                .bind("status", g.status().name())
                .bind("currency", g.currency().getCurrencyCode())
                .bind("priority", g.priority());
        spec = bind(spec, "target", g.manualTarget(), BigDecimal.class);
        spec = bind(spec, "date", g.targetDate(), LocalDate.class);
        spec = bind(spec, "precision", g.datePrecision() == null ? null : g.datePrecision().name(), String.class);
        spec = bind(spec, "monthly", g.plannedMonthly(), BigDecimal.class);
        spec = bind(spec, "rate", g.expectedReturnRate(), BigDecimal.class);
        spec = bind(spec, "account", g.linkedAccountId(), UUID.class);
        spec = bind(spec, "destination", g.profile().destination(), String.class);
        spec = bind(spec, "duration", g.profile().durationLabel(), String.class);
        spec = bind(spec, "quote", g.profile().motivationQuote(), String.class);
        spec = bind(spec, "notes", g.profile().notes(), String.class);
        return bind(spec, "achieved", g.achievedAt() == null ? null : g.achievedAt().atOffset(ZoneOffset.UTC), OffsetDateTime.class);
    }

    private static GenericExecuteSpec bindPlace(GenericExecuteSpec spec, WorkspaceId workspaceId, GoalPlace p) {
        spec = spec.bind("id", p.id())
                .bind("ws", workspaceId.value())
                .bind("name", p.name())
                .bind("visited", p.visited())
                .bind("sort", p.sortOrder());
        spec = bind(spec, "note", p.note(), String.class);
        return bind(spec, "cost", p.estimatedCost(), BigDecimal.class);
    }

    private static <T> GenericExecuteSpec bind(GenericExecuteSpec spec, String name, T value, Class<T> type) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    private static SavingsGoal toGoal(Readable row) {
        Currency currency = Currency.getInstance(row.get("currency", String.class).strip());
        String precision = row.get("date_precision", String.class);
        OffsetDateTime achieved = row.get("achieved_at", OffsetDateTime.class);
        return new SavingsGoal(row.get("id", UUID.class), new WorkspaceId(row.get("workspace_id", UUID.class)),
                row.get("name", String.class), GoalStatus.valueOf(row.get("status", String.class)),
                money(row, "target_amount", currency), currency, row.get("target_date", LocalDate.class),
                precision == null ? null : DatePrecision.valueOf(precision), money(row, "planned_monthly", currency),
                row.get("expected_return_rate", BigDecimal.class), row.get("linked_account_id", UUID.class),
                row.get("priority", Integer.class),
                new GoalProfile(row.get("destination", String.class), row.get("duration_label", String.class),
                        row.get("motivation_quote", String.class), row.get("notes", String.class)),
                achieved == null ? null : achieved.toInstant(), money(row, "items_total", currency), money(row, "saved", currency),
                row.get("cover_asset_id", UUID.class));
    }

    private static BigDecimal money(Readable row, String column, Currency currency) {
        BigDecimal value = row.get(column, BigDecimal.class);
        return value == null ? null : new Money(value, currency).amount();
    }
}
