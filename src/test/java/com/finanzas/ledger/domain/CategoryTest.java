package com.finanzas.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategoryTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());

    private static Category root(String name, CategoryKind kind) {
        return Category.create(WS, name, kind, null);
    }

    @Test
    void crea_una_categoria_de_primer_nivel() {
        Category c = root("  Comida ", CategoryKind.EXPENSE);
        assertThat(c.name()).isEqualTo("Comida");
        assertThat(c.isRoot()).isTrue();
        assertThat(c.archived()).isFalse();
        assertThat(c.parentId()).isNull();
    }

    @Test
    void el_nombre_es_obligatorio_y_admite_hasta_80_caracteres() {
        for (String bad : new String[] {null, "", " ", "x".repeat(81)}) {
            assertThat(Expect.thrown(ValidationException.class, () -> root(bad, CategoryKind.EXPENSE)).field()).isEqualTo("name");
        }
        assertThat(root("x".repeat(80), CategoryKind.INCOME).name()).hasSize(80);
    }

    @Test
    void una_subcategoria_es_del_mismo_tipo_que_su_padre() {
        Category parent = root("Comida", CategoryKind.EXPENSE);
        Category child = Category.create(WS, "Desayuno", CategoryKind.EXPENSE, parent);
        assertThat(child.parentId()).isEqualTo(parent.id());
        assertThat(child.isRoot()).isFalse();

        BusinessRuleException e = Expect.thrown(BusinessRuleException.class,
                () -> Category.create(WS, "Sueldo extra", CategoryKind.INCOME, parent));
        assertThat(e.code()).isEqualTo("CATEGORY_KIND_MISMATCH");
    }

    @Test
    void solo_se_admite_un_nivel_de_subcategorias() {
        Category parent = root("Comida", CategoryKind.EXPENSE);
        Category child = Category.create(WS, "Desayuno", CategoryKind.EXPENSE, parent);
        ValidationException e = Expect.thrown(ValidationException.class,
                () -> Category.create(WS, "Pan", CategoryKind.EXPENSE, child));
        assertThat(e.field()).isEqualTo("parentId");
    }

    @Test
    void una_categoria_no_puede_ser_su_propio_padre() {
        Category c = root("Comida", CategoryKind.EXPENSE);
        assertThat(Expect.thrown(ValidationException.class, () -> c.withChanges("Comida", CategoryKind.EXPENSE, c)).field())
                .isEqualTo("parentId");
    }

    @Test
    void el_padre_debe_ser_del_mismo_espacio() {
        Category foreign = Category.create(new WorkspaceId(UUID.randomUUID()), "Comida", CategoryKind.EXPENSE, null);
        Expect.thrown(IllegalArgumentException.class, () -> Category.create(WS, "Desayuno", CategoryKind.EXPENSE, foreign));
    }

    @Test
    void cambiar_datos_conserva_id_y_archivado() {
        Category original = root("Comida", CategoryKind.EXPENSE).archive();
        Category changed = original.withChanges("Alimentos", CategoryKind.EXPENSE, null);
        assertThat(changed.id()).isEqualTo(original.id());
        assertThat(changed.archived()).isTrue();
        assertThat(changed.name()).isEqualTo("Alimentos");
    }

    @Test
    void interpreta_el_tipo_sin_distinguir_mayusculas() {
        assertThat(CategoryKind.parse(" expense ", "kind")).isEqualTo(CategoryKind.EXPENSE);
        assertThat(CategoryKind.parseOptional(null, "kind")).isNull();
        assertThat(Expect.thrown(ValidationException.class, () -> CategoryKind.parse(null, "kind")).field()).isEqualTo("kind");
        assertThat(Expect.thrown(ValidationException.class, () -> CategoryKind.parseOptional("OTRO", "kind")).field()).isEqualTo("kind");
    }
}
