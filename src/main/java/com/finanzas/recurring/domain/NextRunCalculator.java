package com.finanzas.recurring.domain;

import java.time.LocalDate;
import java.time.YearMonth;

/** En qué fecha toca una regla mensual. En un mes más corto que el día pedido, toca su último día. */
public final class NextRunCalculator {

    private NextRunCalculator() {
    }

    public static LocalDate occurrenceIn(YearMonth month, int dayOfMonth) {
        return month.atDay(Math.min(dayOfMonth, month.lengthOfMonth()));
    }

    /** La primera fecha que toca desde {@code month} y no antes de {@code startDate}. */
    public static LocalDate firstFrom(YearMonth month, LocalDate startDate, int dayOfMonth) {
        YearMonth startMonth = YearMonth.from(startDate);
        YearMonth first = month.isBefore(startMonth) ? startMonth : month;
        LocalDate occurrence = occurrenceIn(first, dayOfMonth);
        return occurrence.isBefore(startDate) ? occurrenceIn(first.plusMonths(1), dayOfMonth) : occurrence;
    }
}
