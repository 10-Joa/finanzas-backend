package com.finanzas.projects.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProjectProgressCalculatorTest {

    private static final WorkspaceId WS = new WorkspaceId(UUID.randomUUID());

    private static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    private static Project project(String budget, String start, String end) {
        return Project.create(WS, new ProjectDraft("Casa", null, budget == null ? null : n(budget), null, null, day(start), day(end), null));
    }

    private static LocalDate day(String value) {
        return value == null ? null : LocalDate.parse(value);
    }

    private static ProjectItem item(UUID areaId, String budget, String start, String end) {
        return ProjectItem.create(UUID.randomUUID(), new ItemDraft("Enchape", areaId, budget == null ? null : n(budget), day(start), day(end), null));
    }

    private static ProjectProgress calculate(Project project, List<ProjectItem> items) {
        return ProjectProgressCalculator.calculate(project, List.of(), items, Map.of(), n("0.00"));
    }

    @Test
    void el_estado_de_un_trabajo_sale_de_lo_pagado() {
        assertThat(ItemStatus.of(n("2000"), n("0"))).isEqualTo(ItemStatus.PENDING);
        assertThat(ItemStatus.of(n("2000"), n("1999.99"))).isEqualTo(ItemStatus.PARTIAL);
        assertThat(ItemStatus.of(n("2000.00"), n("2000"))).isEqualTo(ItemStatus.PAID);
        assertThat(ItemStatus.of(n("2000"), n("2000.01"))).isEqualTo(ItemStatus.OVER_BUDGET);
        assertThat(ItemStatus.of(n("0.00"), n("0"))).isEqualTo(ItemStatus.PENDING);
        assertThat(ItemStatus.of(n("0.00"), n("50"))).isEqualTo(ItemStatus.PAID);
    }

    @Test
    void suma_por_area_y_cuenta_tambien_lo_pagado_sin_trabajo() {
        ProjectArea kitchen = ProjectArea.create(UUID.randomUUID(), "Cocina", null);
        ProjectArea empty = ProjectArea.create(UUID.randomUUID(), "Sala", null);
        ProjectItem floor = item(kitchen.id(), "2000", null, null);
        ProjectItem paint = item(kitchen.id(), "500", null, null);
        ProjectItem loose = item(null, "300", null, null);

        ProjectProgress p = ProjectProgressCalculator.calculate(project("15000", null, null), List.of(kitchen, empty),
                List.of(floor, paint, loose), Map.of(floor.id(), n("1000.00"), loose.id(), n("350.00")), n("150.00"));

        assertThat(p.budget()).isEqualByComparingTo("15000");
        assertThat(p.paid()).isEqualByComparingTo("1500");
        assertThat(p.remaining()).isEqualByComparingTo("13500");
        assertThat(p.areas()).hasSize(2);
        assertThat(p.areas().get(0).budget()).isEqualByComparingTo("2500");
        assertThat(p.areas().get(0).paid()).isEqualByComparingTo("1000");
        assertThat(p.areas().get(0).items()).extracting(ProjectProgress.ItemProgress::status).containsExactly(ItemStatus.PARTIAL, ItemStatus.PENDING);
        assertThat(p.areas().get(1).items()).isEmpty();
        assertThat(p.unassignedItems()).hasSize(1);
        assertThat(p.unassignedItems().get(0).status()).isEqualTo(ItemStatus.OVER_BUDGET);
        assertThat(p.unassignedItems().get(0).remaining()).isEqualByComparingTo("-50");
    }

    @Test
    void agregar_trabajos_no_cambia_el_presupuesto_que_puso_la_persona() {
        ProjectItem bath = item(null, "400", null, null);
        ProjectProgress p = ProjectProgressCalculator.calculate(project("1500", null, null), List.of(), List.of(bath), Map.of(), n("500.00"));
        assertThat(p.budget()).isEqualByComparingTo("1500");
        assertThat(p.remaining()).isEqualByComparingTo("1000");
        // Aunque sumen más que el total
        assertThat(calculate(project("1500", null, null), List.of(bath, item(null, "2000", null, null))).budget()).isEqualByComparingTo("1500");
    }

    @Test
    void sin_total_el_presupuesto_es_la_suma_de_los_trabajos() {
        List<ProjectItem> items = List.of(item(null, "400", null, null), item(null, "300", null, null));
        assertThat(calculate(project(null, null, null), items).budget()).isEqualByComparingTo("700");
        assertThat(calculate(project("0", null, null), items).budget()).isEqualByComparingTo("700");
    }

    @Test
    void sin_presupuesto_en_los_trabajos_vale_el_total_y_sin_ninguno_no_hay() {
        assertThat(calculate(project("15000", null, null), List.of()).budget()).isEqualByComparingTo("15000");
        ProjectProgress p = calculate(project("15000", null, null), List.of(item(null, null, null, null)));
        assertThat(p.budget()).isEqualByComparingTo("15000");
        assertThat(p.unassignedItems().get(0).remaining()).isNull();
        ProjectProgress none = calculate(project(null, null, null), List.of());
        assertThat(none.budget()).isNull();
        assertThat(none.remaining()).isNull();
        assertThat(none.paid()).isEqualByComparingTo("0");
    }

    @Test
    void la_duracion_sale_de_las_fechas_del_proyecto_o_de_sus_trabajos() {
        assertThat(calculate(project(null, "2026-11-16", "2026-12-27"), List.of()).durationWeeks()).isEqualTo(6);
        assertThat(calculate(project(null, "2026-11-16", "2026-12-28"), List.of()).durationWeeks()).isEqualTo(7);
        assertThat(calculate(project(null, "2026-11-16", "2026-11-16"), List.of()).durationWeeks()).isEqualTo(1);
        List<ProjectItem> items = List.of(item(null, null, "2026-11-20", "2026-11-22"), item(null, null, "2026-11-16", null),
                item(null, null, null, "2026-11-29"));
        assertThat(calculate(project(null, null, null), items).durationWeeks()).isEqualTo(2);
        assertThat(calculate(project(null, "2026-11-23", null), items).durationWeeks()).isEqualTo(1);
        assertThat(calculate(project(null, "2027-01-01", null), items).durationWeeks()).isNull();
        assertThat(calculate(project(null, null, null), List.of()).durationWeeks()).isNull();
    }
}
