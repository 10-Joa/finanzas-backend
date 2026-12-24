package com.finanzas.ledger.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.support.Expect;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategoryServicesTest {

    private final LedgerScenario s = new LedgerScenario();

    private Category create(String name, String kind, UUID parentId) {
        return s.manageCategories.create(s.editor(), new CategoryCommand(name, kind, parentId)).block();
    }

    private List<Category> list(String kind) {
        return s.listCategories.list(s.viewer(), kind).collectList().block();
    }

    // ---- siembra ----

    @Test
    void siembra_las_16_categorias_iniciales_una_sola_vez() {
        assertThat(s.seed.seedFor(s.ws1).block()).isTrue();
        assertThat(s.categories.all()).hasSize(16);
        assertThat(s.seed.seedFor(s.ws1).block()).isFalse();
        assertThat(s.categories.all()).hasSize(16);
    }

    @Test
    void no_vuelve_a_sembrar_lo_que_la_persona_borro() {
        s.seed.seedFor(s.ws1).block();
        for (Category c : List.copyOf(s.categories.all())) {
            s.manageCategories.delete(s.owner(), c.id()).block();
        }
        assertThat(list(null)).isEmpty();
        assertThat(s.seed.seedFor(s.ws1).block()).isFalse();
    }

    @Test
    void rellena_solo_los_espacios_que_no_tienen_ninguna() {
        s.categories.knowWorkspace(s.ws1);
        s.categories.knowWorkspace(s.ws2);
        create("Mía", "EXPENSE", null);   // ws1 ya tiene una

        assertThat(s.seed.seedAllMissing().block()).isEqualTo(1);
        assertThat(s.categories.all().stream().filter(c -> c.workspaceId().equals(s.ws2))).hasSize(16);
        assertThat(s.categories.all().stream().filter(c -> c.workspaceId().equals(s.ws1))).hasSize(1);
        assertThat(s.seed.seedAllMissing().block()).isEqualTo(0);
    }

    // ---- listar ----

    @Test
    void un_espacio_sin_categorias_recibe_las_iniciales_al_listar() {
        List<Category> all = list(null);
        assertThat(all).hasSize(16);
        assertThat(all.get(0).name()).isEqualTo("Comida");
    }

    @Test
    void filtra_por_tipo_y_rechaza_un_tipo_invalido() {
        s.seed.seedFor(s.ws1).block();
        assertThat(list("income")).hasSize(4).allSatisfy(c -> assertThat(c.kind()).isEqualTo(CategoryKind.INCOME));
        assertThat(list("EXPENSE")).hasSize(12);
        assertThat(Expect.thrown(ValidationException.class, () -> list("OTRO")).field()).isEqualTo("kind");
    }

    @Test
    void un_espacio_no_ve_las_categorias_de_otro() {
        create("Gym", "EXPENSE", null);
        List<Category> other = s.listCategories.list(s.access(s.ws2, WorkspaceRole.VIEWER), null).collectList().block();
        assertThat(other).extracting(Category::name).doesNotContain("Gym");
    }

    // ---- crear ----

    @Test
    void crea_una_categoria_y_una_subcategoria() {
        Category comida = create("  Comida ", "expense", null);
        Category desayuno = create("Desayuno", "EXPENSE", comida.id());

        assertThat(comida.name()).isEqualTo("Comida");
        assertThat(comida.kind()).isEqualTo(CategoryKind.EXPENSE);
        assertThat(desayuno.parentId()).isEqualTo(comida.id());
    }

    @Test
    void el_nombre_repetido_es_category_name_taken_por_tipo_y_padre() {
        Category comida = create("Comida", "EXPENSE", null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> create("COMIDA", "EXPENSE", null)).code()).isEqualTo("CATEGORY_NAME_TAKEN");

        // mismo nombre en otro tipo, o bajo otro padre, sí se permite
        assertThat(create("Comida", "INCOME", null)).isNotNull();
        Category otra = create("Otra", "EXPENSE", null);
        create("Desayuno", "EXPENSE", comida.id());
        assertThat(create("Desayuno", "EXPENSE", otra.id())).isNotNull();
        assertThat(Expect.thrown(BusinessRuleException.class, () -> create("desayuno", "EXPENSE", comida.id())).code()).isEqualTo("CATEGORY_NAME_TAKEN");
    }

    @Test
    void una_subcategoria_de_otro_tipo_es_category_kind_mismatch() {
        Category comida = create("Comida", "EXPENSE", null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> create("Extra", "INCOME", comida.id())).code()).isEqualTo("CATEGORY_KIND_MISMATCH");
    }

    @Test
    void solo_un_nivel_y_el_padre_debe_existir_en_el_espacio() {
        Category comida = create("Comida", "EXPENSE", null);
        Category desayuno = create("Desayuno", "EXPENSE", comida.id());
        assertThat(Expect.thrown(ValidationException.class, () -> create("Pan", "EXPENSE", desayuno.id())).field()).isEqualTo("parentId");
        assertThat(Expect.thrown(ValidationException.class, () -> create("Pan", "EXPENSE", UUID.randomUUID())).field()).isEqualTo("parentId");

        Category foreign = s.manageCategories.create(s.access(s.ws2, WorkspaceRole.OWNER), new CategoryCommand("Ajena", "EXPENSE", null)).block();
        assertThat(Expect.thrown(ValidationException.class, () -> create("Pan", "EXPENSE", foreign.id())).field()).isEqualTo("parentId");
    }

    @Test
    void datos_invalidos_y_permisos() {
        assertThat(Expect.thrown(ValidationException.class, () -> create("", "EXPENSE", null)).field()).isEqualTo("name");
        assertThat(Expect.thrown(ValidationException.class, () -> create("A", "OTRO", null)).field()).isEqualTo("kind");
        assertThat(Expect.thrown(ValidationException.class, () -> create("A", null, null)).field()).isEqualTo("kind");
        assertThat(Expect.thrown(ForbiddenException.class,
                () -> s.manageCategories.create(s.viewer(), new CategoryCommand("A", "EXPENSE", null)).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(s.categories.all()).isEmpty();
    }

    // ---- editar ----

    @Test
    void renombra_y_mueve_una_categoria() {
        Category comida = create("Comida", "EXPENSE", null);
        Category otra = create("Otra", "EXPENSE", null);

        Category renamed = s.manageCategories.update(s.editor(), comida.id(), new CategoryCommand("Alimentos", "EXPENSE", null)).block();
        assertThat(renamed.name()).isEqualTo("Alimentos");
        assertThat(renamed.id()).isEqualTo(comida.id());

        Category moved = s.manageCategories.update(s.editor(), otra.id(), new CategoryCommand("Otra", "EXPENSE", comida.id())).block();
        assertThat(moved.parentId()).isEqualTo(comida.id());
    }

    @Test
    void editar_con_el_nombre_de_otra_es_taken_pero_con_el_propio_no() {
        Category comida = create("Comida", "EXPENSE", null);
        create("Salud", "EXPENSE", null);
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> s.manageCategories.update(s.editor(), comida.id(), new CategoryCommand("SALUD", "EXPENSE", null)).block()).code())
                .isEqualTo("CATEGORY_NAME_TAKEN");
        assertThat(s.manageCategories.update(s.editor(), comida.id(), new CategoryCommand("COMIDA", "EXPENSE", null)).block().name()).isEqualTo("COMIDA");
    }

    @Test
    void el_tipo_no_cambia_si_tiene_movimientos_o_subcategorias_pero_si_cuando_esta_libre() {
        Category used = create("Usada", "EXPENSE", null);
        s.usage.categoryHasTransactions(used.id());
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> s.manageCategories.update(s.editor(), used.id(), new CategoryCommand("Usada", "INCOME", null)).block()).code())
                .isEqualTo("CATEGORY_KIND_MISMATCH");

        Category parent = create("Padre", "EXPENSE", null);
        create("Hija", "EXPENSE", parent.id());
        assertThat(Expect.thrown(BusinessRuleException.class,
                () -> s.manageCategories.update(s.editor(), parent.id(), new CategoryCommand("Padre", "INCOME", null)).block()).code())
                .isEqualTo("CATEGORY_KIND_MISMATCH");

        Category free = create("Libre", "EXPENSE", null);
        assertThat(s.manageCategories.update(s.editor(), free.id(), new CategoryCommand("Libre", "INCOME", null)).block().kind())
                .isEqualTo(CategoryKind.INCOME);
    }

    @Test
    void no_hay_mas_de_un_nivel_ni_categoria_que_sea_su_propio_padre() {
        Category parent = create("Padre", "EXPENSE", null);
        create("Hija", "EXPENSE", parent.id());
        Category other = create("Otra", "EXPENSE", null);

        // una categoría con subcategorías no puede pasar a ser subcategoría
        assertThat(Expect.thrown(ValidationException.class,
                () -> s.manageCategories.update(s.editor(), parent.id(), new CategoryCommand("Padre", "EXPENSE", other.id())).block()).field())
                .isEqualTo("parentId");
        // ni ser su propio padre
        assertThat(Expect.thrown(ValidationException.class,
                () -> s.manageCategories.update(s.editor(), other.id(), new CategoryCommand("Otra", "EXPENSE", other.id())).block()).field())
                .isEqualTo("parentId");
    }

    @Test
    void editar_lo_inexistente_ajeno_o_sin_permiso() {
        Category c = create("Comida", "EXPENSE", null);
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageCategories.update(s.editor(), UUID.randomUUID(), new CategoryCommand("X", "EXPENSE", null)).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageCategories.update(s.access(s.ws2, WorkspaceRole.OWNER), c.id(),
                new CategoryCommand("X", "EXPENSE", null)).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(ForbiddenException.class,
                () -> s.manageCategories.update(s.viewer(), c.id(), new CategoryCommand("X", "EXPENSE", null)).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
    }

    // ---- borrar ----

    @Test
    void sin_movimientos_se_borra_y_su_nombre_queda_libre() {
        Category c = create("Gym", "EXPENSE", null);
        s.manageCategories.delete(s.editor(), c.id()).block();

        assertThat(s.categories.isDeleted(c.id())).isTrue();
        assertThat(s.categories.all().stream().filter(x -> !s.categories.isDeleted(x.id()))).isEmpty();
        assertThat(create("Gym", "EXPENSE", null)).isNotNull();
    }

    @Test
    void con_movimientos_se_archiva_y_sigue_en_la_lista_marcada() {
        Category c = create("Gym", "EXPENSE", null);
        s.usage.categoryHasTransactions(c.id());

        s.manageCategories.delete(s.editor(), c.id()).block();

        assertThat(s.categories.isDeleted(c.id())).isFalse();
        assertThat(list(null)).hasSize(1);
        assertThat(list(null).get(0).archived()).isTrue();
    }

    @Test
    void borrar_un_padre_se_lleva_sus_subcategorias_y_archiva_las_que_tienen_movimientos() {
        Category parent = create("Comida", "EXPENSE", null);
        Category used = create("Desayuno", "EXPENSE", parent.id());
        Category free = create("Cena", "EXPENSE", parent.id());
        s.usage.categoryHasTransactions(used.id());

        s.manageCategories.delete(s.editor(), parent.id()).block();

        assertThat(s.categories.isDeleted(parent.id())).isTrue();
        assertThat(s.categories.isDeleted(free.id())).isTrue();
        assertThat(s.categories.isDeleted(used.id())).isFalse();
        assertThat(list(null)).extracting(Category::id).containsExactly(used.id());
        assertThat(list(null).get(0).archived()).isTrue();
    }

    @Test
    void borrar_exige_editor_y_una_categoria_del_espacio() {
        Category c = create("Gym", "EXPENSE", null);
        assertThat(Expect.thrown(ForbiddenException.class, () -> s.manageCategories.delete(s.viewer(), c.id()).block()).code()).isEqualTo("ROLE_INSUFFICIENT");
        assertThat(Expect.thrown(NotFoundException.class,
                () -> s.manageCategories.delete(s.access(s.ws2, WorkspaceRole.OWNER), c.id()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(Expect.thrown(NotFoundException.class, () -> s.manageCategories.delete(s.editor(), UUID.randomUUID()).block()).code()).isEqualTo("NOT_FOUND");
        assertThat(s.categories.isDeleted(c.id())).isFalse();
    }

    // ---- reactivar ----

    private void archive(Category category) {
        s.usage.categoryHasTransactions(category.id());
        s.manageCategories.delete(s.editor(), category.id()).block();
    }

    @Test
    void reactivar_una_subcategoria_reactiva_tambien_a_su_padre() {
        Category parent = create("Comida", "EXPENSE", null);
        Category child = create("Desayuno", "EXPENSE", parent.id());
        s.usage.categoryHasTransactions(child.id());
        archive(parent);
        assertThat(list(null)).allMatch(Category::archived);

        assertThat(s.manageCategories.restore(s.editor(), child.id()).block()).isEqualTo(child);
        assertThat(list(null)).containsExactlyInAnyOrder(parent, child);
    }

    @Test
    void una_subcategoria_cuyo_padre_se_borro_vuelve_a_primer_nivel_si_el_nombre_esta_libre() {
        Category parent = create("Comida", "EXPENSE", null);
        Category child = create("Desayuno", "EXPENSE", parent.id());
        s.usage.categoryHasTransactions(child.id());
        s.manageCategories.delete(s.editor(), parent.id()).block();   // el padre se borra y la hija se archiva

        Category other = create("Desayuno", "EXPENSE", null);
        assertThat(Expect.thrown(BusinessRuleException.class, () -> s.manageCategories.restore(s.editor(), child.id()).block()).code())
                .isEqualTo("CATEGORY_NAME_TAKEN");
        s.manageCategories.delete(s.editor(), other.id()).block();

        Category restored = s.manageCategories.restore(s.editor(), child.id()).block();
        assertThat(restored.parentId()).isNull();
        assertThat(restored.archived()).isFalse();
    }

    @Test
    void reactivar_exige_editor_y_una_categoria_del_espacio() {
        Category c = create("Comida", "EXPENSE", null);
        assertThat(s.manageCategories.restore(s.editor(), c.id()).block()).isEqualTo(c);
        Expect.thrown(ForbiddenException.class, () -> s.manageCategories.restore(s.viewer(), c.id()).block());
        Expect.thrown(NotFoundException.class, () -> s.manageCategories.restore(s.access(s.ws2, WorkspaceRole.OWNER), c.id()).block());
    }
}
