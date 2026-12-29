package com.finanzas.savings.adapter.out.persistence;

import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.GoalTotal;
import com.finanzas.shared.domain.UserId;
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

/** Adaptador de salida: aportes en PostgreSQL. Toda sentencia lleva workspace_id. */
@Repository
class R2dbcContributionRepository implements ContributionRepository {

    private static final String SELECT = "SELECT id, goal_id, date, amount, note, transaction_id, created_by "
            + "FROM savings_contributions WHERE workspace_id = :ws ";

    private final DatabaseClient db;

    R2dbcContributionRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Contribution> save(WorkspaceId workspaceId, Contribution c) {
        GenericExecuteSpec spec = db.sql("INSERT INTO savings_contributions (id, workspace_id, goal_id, date, amount, "
                        + "transaction_id, note, created_by) VALUES (:id, :ws, :goal, :date, :amount, :transaction, :note, :user)")
                .bind("id", c.id())
                .bind("ws", workspaceId.value())
                .bind("goal", c.goalId())
                .bind("date", c.date())
                .bind("amount", c.amount())
                .bind("user", c.createdBy().value());
        spec = c.transactionId() == null ? spec.bindNull("transaction", UUID.class) : spec.bind("transaction", c.transactionId());
        spec = c.note() == null ? spec.bindNull("note", String.class) : spec.bind("note", c.note());
        return spec.fetch().rowsUpdated().thenReturn(c);
    }

    @Override
    public Mono<Void> update(WorkspaceId workspaceId, Contribution c) {
        GenericExecuteSpec spec = db.sql("UPDATE savings_contributions SET date = :date, amount = :amount, note = :note "
                + "WHERE id = :id AND workspace_id = :ws AND deleted_at IS NULL");
        return (c.note() == null ? spec.bindNull("note", String.class) : spec.bind("note", c.note()))
                .bind("date", c.date())
                .bind("amount", c.amount())
                .bind("id", c.id())
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Flux<Contribution> findByGoal(WorkspaceId workspaceId, UUID goalId) {
        return db.sql(SELECT + "AND goal_id = :goal AND deleted_at IS NULL ORDER BY date DESC, created_at DESC, id")
                .bind("ws", workspaceId.value())
                .bind("goal", goalId)
                .map(R2dbcContributionRepository::toContribution)
                .all();
    }

    @Override
    public Mono<Contribution> findAnyById(WorkspaceId workspaceId, UUID id) {
        return db.sql(SELECT + "AND id = :id")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(R2dbcContributionRepository::toContribution)
                .one();
    }

    @Override
    public Mono<Contribution> findByTransaction(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql(SELECT + "AND transaction_id = :transaction AND deleted_at IS NULL")
                .bind("ws", workspaceId.value())
                .bind("transaction", transactionId)
                .map(R2dbcContributionRepository::toContribution)
                .one();
    }

    @Override
    public Mono<Boolean> existsForTransaction(WorkspaceId workspaceId, UUID transactionId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM savings_contributions WHERE workspace_id = :ws AND transaction_id = :transaction) AS found")
                .bind("ws", workspaceId.value())
                .bind("transaction", transactionId)
                .map(row -> row.get("found", Boolean.class))
                .one();
    }

    @Override
    public Flux<GoalTotal> totals(WorkspaceId workspaceId, LocalDate from, LocalDate to) {
        return db.sql("SELECT c.goal_id, SUM(c.amount) AS total FROM savings_contributions c "
                        + "JOIN savings_goals g ON g.id = c.goal_id AND g.workspace_id = c.workspace_id AND g.deleted_at IS NULL "
                        + "WHERE c.workspace_id = :ws AND c.date BETWEEN :from AND :to AND c.deleted_at IS NULL "
                        + "GROUP BY c.goal_id ORDER BY c.goal_id")
                .bind("ws", workspaceId.value()).bind("from", from).bind("to", to)
                .map(row -> new GoalTotal(row.get("goal_id", UUID.class), row.get("total", BigDecimal.class)))
                .all();
    }

    @Override
    public Mono<BigDecimal> sumSince(WorkspaceId workspaceId, UUID goalId, LocalDate from) {
        return db.sql("SELECT COALESCE(SUM(amount), 0) AS total FROM savings_contributions "
                        + "WHERE workspace_id = :ws AND goal_id = :goal AND date >= :from AND deleted_at IS NULL")
                .bind("ws", workspaceId.value())
                .bind("goal", goalId)
                .bind("from", from)
                .map(row -> row.get("total", BigDecimal.class))
                .one();
    }

    @Override
    public Mono<Void> markContributionDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return markDeleted("id", workspaceId, id, at);
    }

    @Override
    public Mono<Void> markDeletedByTransaction(WorkspaceId workspaceId, UUID transactionId, Instant at) {
        return markDeleted("transaction_id", workspaceId, transactionId, at);
    }

    @Override
    public Mono<Void> markDeletedByGoal(WorkspaceId workspaceId, UUID goalId, Instant at) {
        return markDeleted("goal_id", workspaceId, goalId, at);
    }

    /** {@code column} es siempre una constante de esta clase, nunca un dato de fuera. */
    private Mono<Void> markDeleted(String column, WorkspaceId workspaceId, UUID id, Instant at) {
        return db.sql("UPDATE savings_contributions SET deleted_at = :at WHERE " + column + " = :id AND workspace_id = :ws "
                        + "AND deleted_at IS NULL")
                .bind("at", at.atOffset(ZoneOffset.UTC))
                .bind("id", id)
                .bind("ws", workspaceId.value())
                .fetch().rowsUpdated()
                .then();
    }

    private static Contribution toContribution(Readable row) {
        return new Contribution(row.get("id", UUID.class), row.get("goal_id", UUID.class), row.get("date", LocalDate.class),
                row.get("amount", BigDecimal.class), row.get("note", String.class), row.get("transaction_id", UUID.class),
                new UserId(row.get("created_by", UUID.class)));
    }
}
