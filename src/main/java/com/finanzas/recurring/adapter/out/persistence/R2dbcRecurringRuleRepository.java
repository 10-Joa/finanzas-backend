package com.finanzas.recurring.adapter.out.persistence;

import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.recurring.domain.RuleType;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Adaptador de salida: reglas recurrentes en PostgreSQL. Toda sentencia lleva workspace_id, salvo
 * {@link #findWorkspacesWithDue}, que es la del job y recorre todos los espacios. {@code next_run} guarda siempre la fecha pendiente, también en las reglas
 * en pausa o terminadas.
 */
@Repository
class R2dbcRecurringRuleRepository implements RecurringRuleRepository {

    private static final String SELECT = "SELECT id, workspace_id, name, type, amount, is_estimated, account_id, category_id, "
            + "day_of_month, day_of_week, start_date, end_date, active, next_run FROM recurring_rules WHERE deleted_at IS NULL ";

    /** Aún genera movimientos: activa y sin haber pasado su fecha de fin. */
    private static final String RUNNING = "AND active AND (end_date IS NULL OR next_run <= end_date) ";

    private final DatabaseClient db;

    R2dbcRecurringRuleRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<RecurringRule> save(RecurringRule rule) {
        return bindFields(db.sql("INSERT INTO recurring_rules (id, workspace_id, name, type, amount, is_estimated, account_id, "
                + "category_id, day_of_month, day_of_week, start_date, end_date, active, next_run) VALUES (:id, :ws, :name, :type, :amount, "
                + ":estimated, :account, :category, :day, :weekday, :start, :end, :active, :next)"), rule)
                .fetch().rowsUpdated().thenReturn(rule);
    }

    @Override
    public Mono<RecurringRule> update(RecurringRule rule) {
        return bindFields(db.sql("UPDATE recurring_rules SET name = :name, type = :type, amount = :amount, "
                + "is_estimated = :estimated, account_id = :account, category_id = :category, day_of_month = :day, day_of_week = :weekday, "
                + "start_date = :start, end_date = :end, active = :active, next_run = :next, updated_at = now(), "
                + "version = version + 1 WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL"), rule)
                .fetch().rowsUpdated().thenReturn(rule);
    }

    @Override
    public Mono<RecurringRule> findById(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, "");
    }

    @Override
    public Mono<RecurringRule> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return find(workspaceId, id, " FOR UPDATE");
    }

    private Mono<RecurringRule> find(WorkspaceId workspaceId, UUID id, String lock) {
        return db.sql(SELECT + "AND workspace_id = :ws AND id = :id" + lock)
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(R2dbcRecurringRuleRepository::toRule)
                .one();
    }

    @Override
    public Flux<RecurringRule> findAll(WorkspaceId workspaceId) {
        return db.sql(SELECT + "AND workspace_id = :ws ORDER BY created_at, id")
                .bind("ws", workspaceId.value())
                .map(R2dbcRecurringRuleRepository::toRule)
                .all();
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE recurring_rules SET deleted_at = :at, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL")
                .bind("at", at.atOffset(ZoneOffset.UTC))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Long> count(WorkspaceId workspaceId) {
        return db.sql("SELECT count(*) AS n FROM recurring_rules WHERE workspace_id = :ws AND deleted_at IS NULL")
                .bind("ws", workspaceId.value())
                .map(row -> row.get("n", Long.class))
                .one();
    }

    @Override
    public Flux<WorkspaceId> findWorkspacesWithDue(LocalDate limit, WorkspaceId after, int max) {
        GenericExecuteSpec query = db.sql("SELECT DISTINCT workspace_id FROM recurring_rules WHERE deleted_at IS NULL " + RUNNING
                        + "AND next_run <= :limit " + (after == null ? "" : "AND workspace_id > :after ") + "ORDER BY workspace_id LIMIT :max")
                .bind("limit", limit)
                .bind("max", max);
        return (after == null ? query : query.bind("after", after.value()))
                .map(row -> new WorkspaceId(row.get("workspace_id", UUID.class)))
                .all();
    }

    @Override
    public Flux<RecurringRule> findDue(WorkspaceId workspaceId, LocalDate limit, int max) {
        return db.sql(SELECT + RUNNING + "AND workspace_id = :ws AND next_run <= :limit ORDER BY next_run, id LIMIT :max")
                .bind("ws", workspaceId.value())
                .bind("limit", limit)
                .bind("max", max)
                .map(R2dbcRecurringRuleRepository::toRule)
                .all();
    }

    @Override
    public Mono<Boolean> advance(RecurringRule from, LocalDate newPending) {
        return db.sql("UPDATE recurring_rules SET next_run = :next, updated_at = now(), version = version + 1 "
                        + "WHERE id = :id AND workspace_id = :ws AND next_run = :expected AND active AND deleted_at IS NULL")
                .bind("next", newPending)
                .bind("id", from.id())
                .bind("ws", from.workspaceId().value())
                .bind("expected", from.pending())
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Boolean> existsRunningWithAccount(WorkspaceId workspaceId, UUID accountId) {
        return exists(RUNNING + "AND account_id = :ref", workspaceId, accountId);
    }

    @Override
    public Mono<Boolean> existsWithCategory(WorkspaceId workspaceId, UUID categoryId) {
        return exists("AND category_id = :ref", workspaceId, categoryId);
    }

    private Mono<Boolean> exists(String condition, WorkspaceId workspaceId, UUID reference) {
        return db.sql("SELECT EXISTS (" + SELECT + "AND workspace_id = :ws " + condition + ") AS found")
                .bind("ws", workspaceId.value())
                .bind("ref", reference)
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    private static GenericExecuteSpec bindFields(GenericExecuteSpec spec, RecurringRule r) {
        GenericExecuteSpec bound = spec.bind("id", r.id())
                .bind("ws", r.workspaceId().value())
                .bind("name", r.name())
                .bind("type", r.type().name())
                .bind("amount", r.amount())
                .bind("estimated", r.estimated())
                .bind("account", r.accountId())
                .bind("category", r.categoryId())
                .bind("start", r.startDate())
                .bind("active", r.active())
                .bind("next", r.pending());
        bound = r.dayOfMonth() == null ? bound.bindNull("day", Integer.class) : bound.bind("day", r.dayOfMonth());
        bound = r.dayOfWeek() == null ? bound.bindNull("weekday", Integer.class) : bound.bind("weekday", r.dayOfWeek().getValue());
        return r.endDate() == null ? bound.bindNull("end", LocalDate.class) : bound.bind("end", r.endDate());
    }

    private static RecurringRule toRule(Readable row) {
        Integer weekday = row.get("day_of_week", Integer.class);
        return new RecurringRule(
                row.get("id", UUID.class),
                new WorkspaceId(row.get("workspace_id", UUID.class)),
                row.get("name", String.class),
                RuleType.valueOf(row.get("type", String.class)),
                row.get("amount", BigDecimal.class),
                Boolean.TRUE.equals(row.get("is_estimated", Boolean.class)),
                row.get("account_id", UUID.class),
                row.get("category_id", UUID.class),
                row.get("day_of_month", Integer.class),
                weekday == null ? null : DayOfWeek.of(weekday),
                row.get("start_date", LocalDate.class),
                row.get("end_date", LocalDate.class),
                Boolean.TRUE.equals(row.get("active", Boolean.class)),
                row.get("next_run", LocalDate.class));
    }
}
