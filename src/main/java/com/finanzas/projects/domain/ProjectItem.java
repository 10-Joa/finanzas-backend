package com.finanzas.projects.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Trabajo de un proyecto. {@code budgetAmount} 0 = sin presupuesto. */
public record ProjectItem(UUID id, UUID projectId, UUID areaId, String name, BigDecimal budgetAmount, LocalDate startDate,
                          LocalDate endDate, int sortOrder) {

    public static ProjectItem create(UUID projectId, ItemDraft draft) {
        return of(UUID.randomUUID(), projectId, draft, 0);
    }

    public ProjectItem revise(ItemDraft draft) {
        return of(id, projectId, draft, sortOrder);
    }

    private static ProjectItem of(UUID id, UUID projectId, ItemDraft d, int defaultOrder) {
        Inputs.dates(d.startDate(), d.endDate());
        return new ProjectItem(id, projectId, d.areaId(), Inputs.name(d.name()),
                Inputs.budget("budgetAmount", d.budgetAmount() == null ? BigDecimal.ZERO : d.budgetAmount()),
                d.startDate(), d.endDate(), d.sortOrder() == null ? defaultOrder : d.sortOrder());
    }
}
