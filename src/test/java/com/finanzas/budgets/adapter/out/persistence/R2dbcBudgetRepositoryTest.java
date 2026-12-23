package com.finanzas.budgets.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.budgets.domain.Budget;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcBudgetRepositoryTest {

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

    private final R2dbcBudgetRepository repository = new R2dbcBudgetRepository(DB);

    private UUID category(WorkspaceId w) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO categories (id, workspace_id, name, kind) VALUES ('" + id + "', '" + w.value() + "', '" + id + "', 'EXPENSE')");
        return id;
    }

    @Test
    void hay_uno_por_categoria_y_mes_y_otro_espacio_no_lo_toca() {
        YearMonth december = YearMonth.of(2026, 12);
        UUID food = category(ws);
        Budget first = repository.upsert(new Budget(UUID.randomUUID(), ws, food, december, new BigDecimal("800.00"))).block();
        Budget second = repository.upsert(new Budget(UUID.randomUUID(), ws, food, december, new BigDecimal("900.00"))).block();
        assertThat(second).isEqualTo(new Budget(first.id(), ws, food, december, new BigDecimal("900.00")));
        assertThat(repository.findByMonth(ws, december).collectList().block()).containsExactly(second);
        assertThat(repository.findByMonth(ws, december.plusMonths(1)).collectList().block()).isEmpty();
        assertThat(repository.find(ws, food, december).block()).isEqualTo(second);
        assertThat(repository.existsWithCategory(ws, food).block()).isTrue();

        assertThat(repository.findById(other, first.id()).block()).isNull();
        assertThat(repository.findByMonth(other, december).collectList().block()).isEmpty();
        repository.delete(other, first.id()).block();
        assertThat(repository.findById(ws, first.id()).block()).isEqualTo(second);
        repository.delete(ws, first.id()).block();
        assertThat(repository.findById(ws, first.id()).block()).isNull();
        assertThat(repository.existsWithCategory(ws, food).block()).isFalse();
    }
}
