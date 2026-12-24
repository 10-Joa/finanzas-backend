package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.BalanceQueryPort;
import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.ledger.domain.AccountType;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Adaptador de salida: saldos calculados en la base de datos (una sola consulta para todas las cuentas). Saldo =
 * saldo inicial + ingresos − egresos − transferencias salientes + transferencias entrantes, solo POSTED y no borrados.
 * Al destino de una transferencia entra to_amount (monedas distintas) o, si es null, el mismo amount.
 */
@Repository
class R2dbcBalanceQuery implements BalanceQueryPort {

    private static final String SQL = "SELECT a.id, a.name, a.type, a.custom_type_id, a.currency, "
            + "a.opening_balance "
            + "+ COALESCE((SELECT SUM(CASE t.type WHEN 'INCOME' THEN t.amount ELSE -t.amount END) FROM transactions t "
            + "WHERE t.workspace_id = a.workspace_id AND t.account_id = a.id AND t.status = 'POSTED' AND t.deleted_at IS NULL), 0) "
            + "+ COALESCE((SELECT SUM(COALESCE(t.to_amount, t.amount)) FROM transactions t "
            + "WHERE t.workspace_id = a.workspace_id AND t.to_account_id = a.id AND t.type = 'TRANSFER' "
            + "AND t.status = 'POSTED' AND t.deleted_at IS NULL), 0) AS balance "
            + "FROM accounts a WHERE a.workspace_id = :ws AND a.deleted_at IS NULL AND a.archived = false "
            + "ORDER BY a.created_at, lower(a.name)";

    private final DatabaseClient db;

    R2dbcBalanceQuery(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Flux<AccountBalance> findBalances(WorkspaceId workspaceId) {
        return db.sql(SQL)
                .bind("ws", workspaceId.value())
                .map((row, metadata) -> new AccountBalance(
                        row.get("id", UUID.class),
                        row.get("name", String.class),
                        AccountType.valueOf(row.get("type", String.class)),
                        row.get("custom_type_id", UUID.class),
                        new Money(row.get("balance", BigDecimal.class),
                                Currency.getInstance(row.get("currency", String.class).strip()))))
                .all();
    }
}
