package com.finanzas.ledger.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.support.PostgresDatabase;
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
        repository.save(category(ws, "Sueldo", CategoryKind.INCOME)).block();
        repository.save(category(ws, "Transporte", CategoryKind.EXPENSE)).block();
        repository.save(category(ws, "Comida", CategoryKind.EXPENSE)).block();

        assertThat(repository.findAll(ws, null).collectList().block()).extracting(Category::name)
                .containsExactly("Transporte", "Comida", "Sueldo");
    }

    private static Category category(WorkspaceId ws, String name, CategoryKind kind) {
        return new Category(UUID.randomUUID(), ws, null, name, kind, false);
    }
}
