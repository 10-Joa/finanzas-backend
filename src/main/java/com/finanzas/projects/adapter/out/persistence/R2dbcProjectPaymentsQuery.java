package com.finanzas.projects.adapter.out.persistence;

import com.finanzas.projects.application.port.out.ProjectPaymentsQueryPort;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Lee de {@code transactions} lo pagado de un proyecto. Solo lectura: los movimientos los escribe ledger. */
@Repository
class R2dbcProjectPaymentsQuery implements ProjectPaymentsQueryPort {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final DatabaseClient db;

    R2dbcProjectPaymentsQuery(DatabaseClient db) {
        this.db = db;
    }

    private record Paid(UUID itemId, BigDecimal amount) {
    }

    @Override
    public Mono<Totals> totals(WorkspaceId workspaceId, UUID projectId) {
        return db.sql("SELECT project_item_id, SUM(COALESCE(amount_base, amount)) AS paid FROM transactions "
                        + "WHERE workspace_id = :ws AND project_id = :project AND type = 'EXPENSE' AND status = 'POSTED' "
                        + "AND deleted_at IS NULL GROUP BY project_item_id")
                .bind("ws", workspaceId.value())
                .bind("project", projectId)
                .map(row -> new Paid(row.get("project_item_id", UUID.class), row.get("paid", BigDecimal.class)))
                .all().collectList()
                .map(rows -> {
                    Map<UUID, BigDecimal> byItem = new HashMap<>();
                    BigDecimal withoutItem = ZERO;
                    for (Paid paid : rows) {
                        if (paid.itemId() == null) {
                            withoutItem = paid.amount();
                        } else {
                            byItem.put(paid.itemId(), paid.amount());
                        }
                    }
                    return new Totals(Map.copyOf(byItem), withoutItem);
                });
    }

    @Override
    public Mono<Boolean> projectHasMovements(WorkspaceId workspaceId, UUID projectId) {
        return exists("project_id", workspaceId, projectId);
    }

    @Override
    public Mono<Boolean> itemHasMovements(WorkspaceId workspaceId, UUID itemId) {
        return exists("project_item_id", workspaceId, itemId);
    }

    /** {@code column} es siempre una constante de esta clase, nunca un dato de fuera. */
    private Mono<Boolean> exists(String column, WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM transactions WHERE workspace_id = :ws AND " + column + " = :id "
                        + "AND deleted_at IS NULL) AS found")
                .bind("ws", workspaceId.value())
                .bind("id", id)
                .map(row -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }
}
