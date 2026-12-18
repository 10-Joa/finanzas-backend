package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DefaultCategoriesTest {

    private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());
    private final List<Category> all = DefaultCategories.forWorkspace(ws);

    @Test
    void trae_12_de_egresos_y_4_de_ingresos_en_ese_orden() {
        assertThat(all).hasSize(16);
        assertThat(all.stream().filter(c -> c.kind() == CategoryKind.EXPENSE).map(Category::name).toList())
                .containsExactlyElementsOf(DefaultCategories.EXPENSE);
        assertThat(all.stream().filter(c -> c.kind() == CategoryKind.INCOME).map(Category::name).toList())
                .containsExactly("Sueldo", "Negocio", "Devoluciones", "Otros ingresos");
        assertThat(all.get(0).name()).isEqualTo("Comida");
    }

    @Test
    void incluye_las_que_usaran_proyectos_y_cuotas() {
        assertThat(DefaultCategories.EXPENSE).contains("Proyectos", "Intereses y comisiones");
    }

    @Test
    void son_de_primer_nivel_del_espacio_con_ids_distintos_y_sin_nombres_repetidos_por_tipo() {
        assertThat(all).allSatisfy(c -> {
            assertThat(c.workspaceId()).isEqualTo(ws);
            assertThat(c.isRoot()).isTrue();
            assertThat(c.archived()).isFalse();
        });
        assertThat(all.stream().map(Category::id).distinct()).hasSize(16);
        assertThat(all.stream().map(c -> c.kind() + Category.nameKey(c.name())).distinct()).hasSize(16);
    }
}
