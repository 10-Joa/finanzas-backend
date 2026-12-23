package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.DefaultCategories;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class R2dbcCategoryRepositoryTest {

    @Test
    void lista_primero_los_egresos_y_despues_los_ingresos_en_el_orden_de_creacion() {
        DatabaseClient db = PostgresDatabase.client();
        R2dbcCategoryRepository repository = new R2dbcCategoryRepository(db);
        WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
        db.sql("INSERT INTO workspaces (id, name, base_currency, timezone) VALUES ('" + ws.value() + "', 'Hogar', 'PEN', 'America/Lima')")
                .fetch().rowsUpdated().block();
        repository.saveDefaults(ws, DefaultCategories.forWorkspace(ws), Instant.parse("2026-12-07T15:00:00Z")).block();

        List<String> expected = new ArrayList<>(DefaultCategories.EXPENSE);
        expected.addAll(DefaultCategories.INCOME);
        assertThat(repository.findAll(ws, null).collectList().block()).extracting(Category::name)
                .containsExactlyElementsOf(expected);
    }
}
