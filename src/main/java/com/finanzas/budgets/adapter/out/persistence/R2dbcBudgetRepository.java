package com.finanzas.budgets.adapter.out.persistence;

import com.finanzas.budgets.application.port.out.BudgetRepository;
import com.finanzas.budgets.domain.Budget;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: presupuestos en PostgreSQL. {@code month} se guarda como el primer día del mes. */
@Repository
class R2dbcBudgetRepository implements BudgetRepository {

    private static final String SELECT = "SELECT b.id, b.workspace_id, b.category_id, b.month, b.limit_amount FROM budgets b ";

    private final DatabaseClient db;

    R2dbcBudgetRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Flux<Budget> findByMonth(WorkspaceId workspaceId, YearMonth month) {
        return db.sql(SELECT + "JOIN categories c ON c.id = b.category_id AND c.workspace_id = b.workspace_id "
                        + "WHERE b.workspace_id = :ws AND b.month = :month ORDER BY lower(c.name), b.id")
                .bind("ws", workspaceId.value())
                .bind("month", month.atDay(1))
                .map(R2dbcBudgetRepository::toBudget).all();
    }

    @Override
    public Mono<Budget> find(WorkspaceId workspaceId, UUID categoryId, YearMonth month) {
        return db.sql(SELECT + "WHERE b.workspace_id = :ws AND b.category_id = :category AND b.month = :month")
                .bind("ws", workspaceId.value())
                .bind("category", categoryId)
                .bind("month", month.atDay(1))
                .map(R2dbcBudgetRepository::toBudget).one();
    }

    @Override
    public Mono<Budget> findById(WorkspaceId workspaceId, UUID id) {
        return db.sql(SELECT + "WHERE b.workspace_id = :ws AND b.id = :id")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(R2dbcBudgetRepository::toBudget).one();
    }

    @Override
    public Mono<Budget> upsert(Budget b) {
        return db.sql("INSERT INTO budgets (id, workspace_id, category_id, month, limit_amount) "
                        + "VALUES (:id, :ws, :category, :month, :limit) "
                        + "ON CONFLICT (workspace_id, category_id, month) DO UPDATE SET limit_amount = excluded.limit_amount "
                        + "RETURNING id, workspace_id, category_id, month, limit_amount")
                .bind("id", b.id())
                .bind("ws", b.workspaceId().value())
                .bind("category", b.categoryId())
                .bind("month", b.month().atDay(1))
                .bind("limit", b.limitAmount())
                .map(R2dbcBudgetRepository::toBudget).one();
    }

    @Override
    public Mono<Void> delete(WorkspaceId workspaceId, UUID id) {
        return db.sql("DELETE FROM budgets WHERE workspace_id = :ws AND id = :id")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Boolean> existsWithCategory(WorkspaceId workspaceId, UUID categoryId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM budgets WHERE workspace_id = :ws AND category_id = :category) AS found")
                .bind("ws", workspaceId.value())
                .bind("category", categoryId)
                .map(row -> row.get("found", Boolean.class)).one();
    }

    private static Budget toBudget(Readable row) {
        return new Budget(row.get("id", UUID.class), new WorkspaceId(row.get("workspace_id", UUID.class)),
                row.get("category_id", UUID.class), YearMonth.from(row.get("month", LocalDate.class)),
                row.get("limit_amount", BigDecimal.class));
    }
}
