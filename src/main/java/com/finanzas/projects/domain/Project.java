package com.finanzas.projects.domain;

import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Un proyecto. {@code budgetTotal} es el presupuesto manual, en la moneda base del espacio. */
public record Project(UUID id, WorkspaceId workspaceId, String name, ProjectStatus status, BigDecimal budgetTotal,
                      String location, String responsible, LocalDate startDate, LocalDate endDate, String note) {

    private static final int MAX_NOTE = 500;

    public static Project create(WorkspaceId workspaceId, ProjectDraft draft) {
        return of(UUID.randomUUID(), workspaceId, draft, ProjectStatus.IDEA);
    }

    /** Reemplaza los datos; si no se indica el estado, conserva el que tenía. */
    public Project revise(ProjectDraft draft) {
        return of(id, workspaceId, draft, status);
    }

    private static Project of(UUID id, WorkspaceId workspaceId, ProjectDraft d, ProjectStatus defaultStatus) {
        Inputs.dates(d.startDate(), d.endDate());
        return new Project(id, workspaceId, Inputs.name(d.name()), d.status() == null ? defaultStatus : d.status(),
                Inputs.budget("budgetTotal", d.budgetTotal()), Inputs.text("location", d.location(), Inputs.MAX_NAME),
                Inputs.text("responsible", d.responsible(), Inputs.MAX_NAME), d.startDate(), d.endDate(),
                Inputs.text("note", d.note(), MAX_NOTE));
    }
}
