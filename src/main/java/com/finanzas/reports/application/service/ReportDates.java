package com.finanzas.reports.application.service;

import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.ValidationException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/** Valida las fechas de los reportes y calcula los rangos que se consultan. */
final class ReportDates {

    static final int DEFAULT_MONTHS = 6;
    static final int MAX_MONTHS = 120;
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2999;

    private ReportDates() {
    }

    static YearMonth month(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("month", "El mes es obligatorio (YYYY-MM)");
        }
        try {
            YearMonth month = YearMonth.parse(value.strip());
            requireYear(month.getYear(), "month");
            return month;
        } catch (DateTimeParseException e) {
            throw new ValidationException("month", "El mes debe tener el formato YYYY-MM");
        }
    }

    /** Las semanas completas que tocan el mes: puede empezar en el mes anterior y terminar en el siguiente. */
    static DateRange weeksOf(YearMonth month, DayOfWeek weekStartsOn) {
        return new DateRange(month.atDay(1).with(TemporalAdjusters.previousOrSame(weekStartsOn)),
                month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(weekStartsOn.minus(1))));
    }

    /** Completa lo que falte y comprueba el orden (422 INVALID_RANGE) y el tamaño del rango. */
    static DateRange months(LocalDate from, LocalDate to, LocalDate today) {
        requireYears(from, to);
        LocalDate end = to;
        if (end == null) {
            end = from != null && from.isAfter(today) ? from : today;
        }
        return limited(from == null ? end.withDayOfMonth(1).minusMonths(DEFAULT_MONTHS - 1L) : from, end);
    }

    /**
     * Sin fechas, el mes en curso completo. Si falta el inicio, el primer día del mes de {@code to}; si falta el final, el
     * último día del mes en curso (o del mes de {@code from}, si es posterior).
     */
    static DateRange month(LocalDate from, LocalDate to, LocalDate today) {
        requireYears(from, to);
        LocalDate end = to;
        if (end == null) {
            end = YearMonth.from(from != null && from.isAfter(today) ? from : today).atEndOfMonth();
        }
        return limited(from == null ? end.withDayOfMonth(1) : from, end);
    }

    /** Comprueba el parámetro {@code months}. */
    static void requireMonths(int months, int max) {
        if (months < 1 || months > max) {
            throw new ValidationException("months", "La cantidad de meses debe estar entre 1 y " + max);
        }
    }

    private static DateRange limited(LocalDate from, LocalDate to) {
        DateRange range = new DateRange(from, to);
        if (countMonths(range) > MAX_MONTHS) {
            throw new ValidationException("from", "El rango admite hasta " + MAX_MONTHS + " meses");
        }
        return range;
    }

    /** Cuántos meses del calendario toca el rango. */
    static long countMonths(DateRange range) {
        return ChronoUnit.MONTHS.between(YearMonth.from(range.from()), YearMonth.from(range.to())) + 1;
    }

    private static void requireYears(LocalDate from, LocalDate to) {
        if (from != null) {
            requireYear(from.getYear(), "from");
        }
        if (to != null) {
            requireYear(to.getYear(), "to");
        }
    }

    private static void requireYear(int year, String field) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new ValidationException(field, "El año debe estar entre " + MIN_YEAR + " y " + MAX_YEAR);
        }
    }
}
