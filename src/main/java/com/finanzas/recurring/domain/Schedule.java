package com.finanzas.recurring.domain;

import com.finanzas.shared.domain.ValidationException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

/**
 * Cuándo toca una regla: un día de cada mes o un día de cada semana; siempre uno de los dos. Un periodo es ese mes o esa
 * semana (de lunes a domingo), y se nombra por su primer día. En un mes más corto que el día pedido, toca su último día.
 */
public record Schedule(Integer dayOfMonth, DayOfWeek dayOfWeek) {

    public Schedule {
        if (dayOfMonth != null && dayOfWeek != null) {
            throw new ValidationException("dayOfWeek", "Elige un día del mes o un día de la semana, no los dos");
        }
        if (dayOfWeek == null && (dayOfMonth == null || dayOfMonth < 1 || dayOfMonth > 31)) {
            throw new ValidationException("dayOfMonth", "El día del mes debe estar entre 1 y 31");
        }
    }

    public boolean weekly() {
        return dayOfWeek != null;
    }

    public LocalDate periodOf(LocalDate date) {
        return weekly() ? date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : date.withDayOfMonth(1);
    }

    /** La fecha que toca en el periodo siguiente al de {@code date}. */
    public LocalDate after(LocalDate date) {
        LocalDate period = periodOf(date);
        return occurrenceIn(weekly() ? period.plusWeeks(1) : period.plusMonths(1));
    }

    /** La primera fecha que toca desde el periodo de {@code from} y no antes de {@code startDate}. */
    public LocalDate firstFrom(LocalDate from, LocalDate startDate) {
        LocalDate occurrence = occurrenceIn(periodOf(from.isBefore(startDate) ? startDate : from));
        return occurrence.isBefore(startDate) ? after(occurrence) : occurrence;
    }

    /** El periodo de esa fecha: {@code 2026-12} o {@code 2026-W52}. La semana es la ISO, con su propio año. */
    public String periodKey(LocalDate date) {
        return weekly() ? "%04d-W%02d".formatted(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
                : YearMonth.from(date).toString();
    }

    private LocalDate occurrenceIn(LocalDate period) {
        return weekly() ? period.with(TemporalAdjusters.nextOrSame(dayOfWeek))
                : period.withDayOfMonth(Math.min(dayOfMonth, period.lengthOfMonth()));
    }
}
