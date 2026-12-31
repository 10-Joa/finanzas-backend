package com.finanzas.ledger.adapter.out.persistence;

import com.finanzas.ledger.application.port.out.CardActivityPort;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.CardDay;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Adaptador de salida: lo gastado y lo pagado con una tarjeta, por día. Una devolución (ingreso) resta de lo gastado, y pasar
 * deuda de una moneda a la otra no es un pago.
 */
@Repository
class R2dbcCardActivity implements CardActivityPort {

    private static final String SQL = """
            WITH c AS (SELECT CAST(:ws AS uuid) AS ws, CAST(:card AS uuid) AS main, CAST(:extra AS uuid) AS extra,
                              CAST(:currency AS char(3)) AS currency)
            SELECT m.date, SUM(CASE WHEN m.account_id = c.main THEN m.spent ELSE 0 END) AS spent,
                   SUM(CASE WHEN m.account_id = c.extra THEN m.spent ELSE 0 END) AS extra_spent,
                   SUM(CASE WHEN m.pays = c.main THEN m.arrived WHEN m.pays = c.extra AND m.currency = c.currency THEN m.amount ELSE 0 END) AS paid,
                   SUM(CASE WHEN m.pays = c.extra AND m.currency <> c.currency THEN m.arrived ELSE 0 END) AS extra_paid
            FROM c JOIN LATERAL (
                SELECT t.date, t.account_id, t.amount, a.currency, COALESCE(t.to_amount, t.amount) AS arrived,
                       CASE t.type WHEN 'EXPENSE' THEN t.amount WHEN 'INCOME' THEN -t.amount ELSE 0 END AS spent,
                       CASE WHEN t.type = 'TRANSFER' AND t.account_id <> c.main AND t.account_id IS DISTINCT FROM c.extra
                            THEN t.to_account_id END AS pays
                FROM transactions t JOIN accounts a ON a.id = t.account_id AND a.workspace_id = t.workspace_id
                WHERE t.workspace_id = c.ws AND t.status = 'POSTED' AND t.deleted_at IS NULL AND t.date >= :from
                  AND (t.account_id IN (c.main, c.extra) OR t.to_account_id IN (c.main, c.extra))
            ) AS m ON true
            GROUP BY m.date ORDER BY m.date""";

    private final DatabaseClient db;

    R2dbcCardActivity(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Flux<CardDay> findDays(Account card, UUID extraId, LocalDate from) {
        return Sql.bind(db.sql(SQL), "extra", extraId, UUID.class)
                .bind("ws", card.workspaceId().value())
                .bind("card", card.id())
                .bind("currency", card.currency().getCurrencyCode())
                .bind("from", from)
                .map(row -> new CardDay(row.get("date", LocalDate.class), row.get("spent", BigDecimal.class),
                        row.get("extra_spent", BigDecimal.class), row.get("paid", BigDecimal.class), row.get("extra_paid", BigDecimal.class)))
                .all();
    }
}
