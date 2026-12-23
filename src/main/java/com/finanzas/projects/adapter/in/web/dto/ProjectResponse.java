package com.finanzas.projects.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.projects.domain.Project;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectResponse(UUID id, String name, String status, BigDecimal budgetTotal, String location,
                              String responsible, LocalDate startDate, LocalDate endDate, String note) {

    public static ProjectResponse of(Project p) {
        return new ProjectResponse(p.id(), p.name(), p.status().name(), p.budgetTotal(), p.location(), p.responsible(),
                p.startDate(), p.endDate(), p.note());
    }
}
