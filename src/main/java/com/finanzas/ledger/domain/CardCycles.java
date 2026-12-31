package com.finanzas.ledger.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Los periodos de una tarjeta: qué día cierra y se paga cada mes. Mandan las fechas del estado de cuenta; sin él, los días de
 * la tarjeta; y sin día de corte, el mes entero.
 */
public final class CardCycles {

    private final Account card;
    private final Map<YearMonth, CardStatement> statements;

    public CardCycles(Account card, Collection<CardStatement> statements) {
        this.card = card;
        this.statements = statements.stream().collect(Collectors.toMap(s -> s.period().value(), Function.identity()));
    }

    public CardStatement statement(YearMonth period) {
        return statements.get(period);
    }

    public LocalDate closing(YearMonth period) {
        CardStatement known = statements.get(period);
        return known != null ? known.closingDate() : day(period, card.closingDay() == null ? 31 : card.closingDay());
    }

    /** Null si la tarjeta no tiene día de pago. Si no es posterior al corte, es del mes siguiente. */
    public LocalDate due(YearMonth period) {
        CardStatement known = statements.get(period);
        if (known != null) {
            return known.dueDate();
        }
        if (card.dueDay() == null) {
            return null;
        }
        boolean nextMonth = card.closingDay() != null && card.dueDay() <= card.closingDay();
        return day(nextMonth ? period.plusMonths(1) : period, card.dueDay());
    }

    /** El periodo donde cae un movimiento de ese día: el primero que aún no había cerrado. */
    public YearMonth periodOf(LocalDate date) {
        YearMonth period = YearMonth.from(date).minusMonths(2);
        while (closing(period).isBefore(date)) {
            period = period.plusMonths(1);
        }
        return period;
    }

    private static LocalDate day(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }
}
