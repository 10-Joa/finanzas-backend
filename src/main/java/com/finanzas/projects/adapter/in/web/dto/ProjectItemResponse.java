package com.finanzas.projects.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.projects.domain.ProjectItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectItemResponse(UUID id, UUID areaId, String name, BigDecimal budgetAmount, LocalDate startDate,
                                  LocalDate endDate, int sortOrder) {

    public static ProjectItemResponse of(ProjectItem i) {
        return new ProjectItemResponse(i.id(), i.areaId(), i.name(), i.budgetAmount(), i.startDate(), i.endDate(), i.sortOrder());
    }
}
