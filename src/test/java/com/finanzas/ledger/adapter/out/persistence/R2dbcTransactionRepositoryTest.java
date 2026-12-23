package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.MovementKey;
import com.finanzas.ledger.domain.Transaction;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcTransactionRepositoryTest {

    private static final DatabaseClient DB = PostgresDatabase.client();

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final WorkspaceId other = new WorkspaceId(UUID.randomUUID());
    private final UserId user = new UserId(UUID.randomUUID());

    private static void sql(String statement) {
        DB.sql(statement).fetch().rowsUpdated().block();
    }

    @BeforeEach
    void seed() {
        for (WorkspaceId w : List.of(ws, other)) {
            sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + w.value() + "', 'Hogar', 'PEN', 'America/Lima')");
        }
        sql("INSERT INTO users (id, email, password_hash, name) VALUES ('" + user.value() + "', '" + user.value() + "@correo.com', 'h', 'Ana')");
    }

    private final R2dbcTransactionRepository repository = new R2dbcTransactionRepository(DB);

    private UUID insert(WorkspaceId w, String date, String amount, String note) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO accounts (id, workspace_id, name, type, currency) VALUES ('" + id + "', '" + w.value() + "', '" + id + "', 'CASH', 'PEN')");
        sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + id + "', '" + w.value() + "', '" + id + "', 'EXPENSE')");
        sql("INSERT INTO transactions (id, workspace_id, created_by, type, date, amount, account_id, category_id, exchange_rate, amount_base, note) VALUES ('"
                + id + "', '" + w.value() + "', '" + user.value() + "', 'EXPENSE', '" + date + "', " + amount + ", '" + id + "', '" + id + "', 1, "
                + amount + ", " + (note == null ? "NULL" : "'" + note + "'") + ")");
        return id;
    }

    @Test
    void borra_varios_y_restaura_uno_sin_tocar_otro_espacio() {
        UUID a = insert(ws, "2026-12-01", "5", "a");
        UUID b = insert(ws, "2026-12-02", "6", null);
        UUID foreign = insert(other, "2026-12-01", "5", "a");
        Transaction before = repository.findById(ws, a).block();
        repository.restore(ws, a).block();
        assertThat(repository.findById(ws, a).block()).isEqualTo(before);   // sin borrar no hay nada que restaurar

        repository.markAllDeleted(ws, List.of(a, b, foreign), Instant.now()).block();
        assertThat(repository.findById(ws, a).block()).isNull();
        assertThat(repository.findById(ws, b).block()).isNull();
        assertThat(repository.findById(other, foreign).block()).isNotNull();

        assertThat(repository.findDeleted(ws, a).block()).usingRecursiveComparison().ignoringFields("version").isEqualTo(before);
        assertThat(repository.findDeleted(other, a).block()).isNull();
        assertThat(repository.findDeleted(other, foreign).block()).isNull();
        repository.restore(other, a).block();
        assertThat(repository.findById(ws, a).block()).isNull();
        repository.restore(ws, a).block();
        assertThat(repository.findById(ws, a).block()).usingRecursiveComparison().ignoringFields("version").isEqualTo(before);
    }

    @Test
    void entrega_fecha_monto_y_nota_de_los_vigentes_del_rango() {
        insert(ws, "2026-11-30", "1", "antes");
        insert(ws, "2026-12-01", "5.50", "Taxi");
        insert(ws, "2026-12-31", "7", null);
        insert(ws, "2027-01-01", "1", "después");
        UUID deleted = insert(ws, "2026-12-10", "9", "borrado");
        repository.markAllDeleted(ws, List.of(deleted), Instant.now()).block();
        insert(other, "2026-12-10", "9", "ajeno");
        assertThat(repository.findKeys(ws, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)).collectList().block()).containsExactlyInAnyOrder(
                new MovementKey(LocalDate.of(2026, 12, 1), new BigDecimal("5.5"), "Taxi"), new MovementKey(LocalDate.of(2026, 12, 31), new BigDecimal("7"), ""));
    }
}
