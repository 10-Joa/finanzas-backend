package com.finanzas.projects.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Presupuesto, pagado, lo que falta y duración de un proyecto, a partir de sus trabajos y de lo pagado en cada uno. */
public final class ProjectProgressCalculator {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final int DAYS_IN_WEEK = 7;

    private ProjectProgressCalculator() {
    }

    /**
     * @param paidByItem      lo pagado en cada trabajo (los que faltan no tienen pagos)
     * @param paidWithoutItem lo pagado directamente al proyecto
     */
    public static ProjectProgress calculate(Project project, List<ProjectArea> areas, List<ProjectItem> items,
                                            Map<UUID, BigDecimal> paidByItem, BigDecimal paidWithoutItem) {
        List<ProjectProgress.ItemProgress> all = items.stream()
                .map(item -> progress(item, paidByItem.getOrDefault(item.id(), ZERO))).toList();
        List<ProjectProgress.AreaProgress> byArea = areas.stream().map(area -> {
            List<ProjectProgress.ItemProgress> own = all.stream().filter(i -> area.id().equals(i.item().areaId())).toList();
            return new ProjectProgress.AreaProgress(area, sum(own.stream().map(i -> i.item().budgetAmount())),
                    sum(own.stream().map(ProjectProgress.ItemProgress::paid)), own);
        }).toList();
        BigDecimal budget = budget(project, items);
        BigDecimal paid = sum(paidByItem.values().stream()).add(paidWithoutItem);
        return new ProjectProgress(budget, paid, budget == null ? null : budget.subtract(paid), durationWeeks(project, items),
                byArea, all.stream().filter(i -> i.item().areaId() == null).toList());
    }

    private static ProjectProgress.ItemProgress progress(ProjectItem item, BigDecimal paid) {
        BigDecimal budget = item.budgetAmount();
        return new ProjectProgress.ItemProgress(item, paid, budget.signum() == 0 ? null : budget.subtract(paid),
                ItemStatus.of(budget, paid));
    }

    /** Manda el total que puso la persona: los trabajos son partes de él. Sin total, vale la suma de los trabajos. */
    private static BigDecimal budget(Project project, List<ProjectItem> items) {
        BigDecimal manual = project.budgetTotal();
        if (manual != null && manual.signum() > 0) {
            return manual;
        }
        BigDecimal fromItems = sum(items.stream().map(ProjectItem::budgetAmount));
        return fromItems.signum() > 0 ? fromItems : manual;
    }

    /** Semanas empezadas, contando los dos extremos. A falta de una fecha del proyecto se usa la de sus trabajos. */
    private static Integer durationWeeks(Project project, List<ProjectItem> items) {
        List<LocalDate> dates = items.stream().flatMap(i -> Stream.of(i.startDate(), i.endDate()))
                .filter(Objects::nonNull).sorted().toList();
        LocalDate start = project.startDate() != null ? project.startDate() : dates.isEmpty() ? null : dates.get(0);
        LocalDate end = project.endDate() != null ? project.endDate() : dates.isEmpty() ? null : dates.get(dates.size() - 1);
        if (start == null || end == null || end.isBefore(start)) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        return Math.toIntExact((days + DAYS_IN_WEEK - 1) / DAYS_IN_WEEK);
    }

    private static BigDecimal sum(Stream<BigDecimal> amounts) {
        return amounts.reduce(ZERO, BigDecimal::add);
    }
}
