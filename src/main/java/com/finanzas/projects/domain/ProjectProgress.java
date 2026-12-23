package com.finanzas.projects.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cómo va un proyecto. {@code budget} y {@code remaining} son null si no hay presupuesto; {@code remaining} es negativo
 * si se pagó de más; {@code durationWeeks} es null si no hay fechas.
 */
public record ProjectProgress(BigDecimal budget, BigDecimal paid, BigDecimal remaining, Integer durationWeeks,
                              List<AreaProgress> areas, List<ItemProgress> unassignedItems) {

    public record AreaProgress(ProjectArea area, BigDecimal budget, BigDecimal paid, List<ItemProgress> items) {
    }

    public record ItemProgress(ProjectItem item, BigDecimal paid, BigDecimal remaining, ItemStatus status) {
    }
}
