package com.finanzas.projects.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.projects.application.port.in.ProjectSummary;
import com.finanzas.projects.domain.ProjectProgress;
import java.math.BigDecimal;
import java.util.List;

/** {@code budget} y {@code remaining} no vienen si no hay presupuesto; {@code durationWeeks}, si no hay fechas. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectSummaryResponse(ProjectResponse project, BigDecimal budget, BigDecimal paid, BigDecimal remaining,
                                     Integer durationWeeks, List<Area> areas, List<Item> unassignedItems,
                                     List<ProjectTransactionResponse> plannedPayments) {

    public record Area(ProjectAreaResponse area, BigDecimal budget, BigDecimal paid, List<Item> items) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(ProjectItemResponse item, BigDecimal paid, BigDecimal remaining, String status) {

        static Item of(ProjectProgress.ItemProgress i) {
            return new Item(ProjectItemResponse.of(i.item()), i.paid(), i.remaining(), i.status().name());
        }
    }

    public static ProjectSummaryResponse of(ProjectSummary s) {
        ProjectProgress p = s.progress();
        return new ProjectSummaryResponse(ProjectResponse.of(s.project()), p.budget(), p.paid(), p.remaining(),
                p.durationWeeks(),
                p.areas().stream().map(a -> new Area(ProjectAreaResponse.of(a.area()), a.budget(), a.paid(),
                        a.items().stream().map(Item::of).toList())).toList(),
                p.unassignedItems().stream().map(Item::of).toList(),
                s.plannedPayments().stream().map(ProjectTransactionResponse::of).toList());
    }
}
