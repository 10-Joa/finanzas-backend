package com.finanzas.projects.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProjectTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());

    private static ProjectDraft draft(String name, ProjectStatus status, String budget, String start, String end) {
        return new ProjectDraft(name, status, budget == null ? null : new BigDecimal(budget), " ", null,
                start == null ? null : LocalDate.parse(start), end == null ? null : LocalDate.parse(end), null);
    }

    private static String invalid(ProjectDraft draft) {
        return Expect.thrown(ValidationException.class, () -> Project.create(WS, draft)).field();
    }

    @Test
    void solo_el_nombre_es_obligatorio() {
        Project p = Project.create(WS, draft("  Casa ", null, null, null, null));
        assertThat(p.name()).isEqualTo("Casa");
        assertThat(p.status()).isEqualTo(ProjectStatus.IDEA);
        assertThat(p.location()).isNull();
        assertThat(invalid(draft(" ", null, null, null, null))).isEqualTo("name");
        assertThat(invalid(draft("x".repeat(121), null, null, null, null))).isEqualTo("name");
    }

    @Test
    void valida_presupuesto_y_fechas() {
        assertThat(invalid(draft("Casa", null, "-1", null, null))).isEqualTo("budgetTotal");
        assertThat(invalid(draft("Casa", null, null, "2026-12-02", "2026-12-01"))).isEqualTo("endDate");
        assertThat(Expect.thrown(ValidationException.class, () -> ProjectItem.create(UUID.randomUUID(), new ItemDraft("Piso", null,
                new BigDecimal("-1"), null, null, null))).field()).isEqualTo("budgetAmount");
        assertThat(Expect.thrown(ValidationException.class, () -> ProjectStatus.parseOptional("OTRO")).field()).isEqualTo("status");
    }

    @Test
    void al_editar_conserva_el_estado_y_la_posicion_que_no_se_envian() {
        Project p = Project.create(WS, draft("Casa", ProjectStatus.IN_PROGRESS, "100", null, null)).revise(draft("Depa", null, null, null, null));
        assertThat(p.status()).isEqualTo(ProjectStatus.IN_PROGRESS);
        assertThat(p.budgetTotal()).isNull();
        ProjectItem item = ProjectItem.create(p.id(), new ItemDraft("Piso", null, BigDecimal.TEN, null, null, 3))
                .revise(new ItemDraft("Techo", null, null, null, null, null));
        assertThat(item.sortOrder()).isEqualTo(3);
        assertThat(item.budgetAmount()).isEqualByComparingTo("0");
        assertThat(ProjectArea.create(p.id(), "Sala", 2).revise("Cocina", null).sortOrder()).isEqualTo(2);
    }
}
