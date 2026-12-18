package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.AccountUsagePort;
import com.finanzas.ledger.application.port.out.CategoryUsagePort;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: ¿tiene movimientos? Cuenta también los borrados (siguen apuntando a la cuenta o categoría). */
@Repository
class R2dbcLedgerUsage implements AccountUsagePort, CategoryUsagePort {

    private final DatabaseClient db;

    R2dbcLedgerUsage(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Boolean> hasTransactions(WorkspaceId workspaceId, UUID accountId) {
        return exists("SELECT EXISTS (SELECT 1 FROM transactions WHERE workspace_id = :ws "
                + "AND (account_id = :id OR to_account_id = :id2)) AS found", workspaceId, accountId);
    }

    @Override
    public Mono<Boolean> hasTransactionsInCategory(WorkspaceId workspaceId, UUID categoryId) {
        return exists("SELECT EXISTS (SELECT 1 FROM transactions WHERE workspace_id = :ws AND category_id = :id) AS found",
                workspaceId, categoryId);
    }

    private Mono<Boolean> exists(String sql, WorkspaceId workspaceId, UUID id) {
        GenericExecuteSpec spec = db.sql(sql)
                .bind("ws", workspaceId.value())
                .bind("id", id);
        if (sql.contains(":id2")) {
            spec = spec.bind("id2", id);   // cada parámetro nombrado se usa una sola vez
        }
        return spec
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }
}
