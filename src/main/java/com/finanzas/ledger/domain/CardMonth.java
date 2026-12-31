package com.finanzas.ledger.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Un periodo de una tarjeta: lo gastado en cada moneda hasta su corte y lo que se pagó por él. {@code statement} trae lo que
 * cobró el banco, si se anotó; {@code dueDate} y {@code statement} pueden ser null.
 */
public record CardMonth(YearMonth period, LocalDate closingDate, LocalDate dueDate, BigDecimal spent, BigDecimal extraSpent,
                        BigDecimal paid, BigDecimal extraPaid, CardStatement statement) {

    /**
     * Los periodos hasta el que está abierto hoy, del más reciente al más antiguo. Un pago es del último periodo ya cerrado;
     * si en ese no había nada que pagar, es un adelanto del que está abierto.
     */
    public static List<CardMonth> of(CardCycles cycles, Collection<CardDay> days, LocalDate today, int count) {
        Map<YearMonth, CardMonth> months = new HashMap<>();
        YearMonth current = cycles.periodOf(today);
        for (int back = 0; back < count; back++) {
            YearMonth p = current.minusMonths(back);
            months.put(p, new CardMonth(p, cycles.closing(p), cycles.due(p), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, cycles.statement(p)));
        }
        for (CardDay day : days) {
            months.computeIfPresent(cycles.periodOf(day.date()), (p, m) -> m.plus(day.spent(), day.extraSpent(), BigDecimal.ZERO, BigDecimal.ZERO));
        }
        for (CardDay day : days) {
            YearMonth open = cycles.periodOf(day.date());
            CardMonth closed = months.get(open.minusMonths(1));
            YearMonth target = closed != null && closed.owes() ? closed.period() : open;
            months.computeIfPresent(target, (p, m) -> m.plus(BigDecimal.ZERO, BigDecimal.ZERO, day.paid(), day.extraPaid()));
        }
        List<CardMonth> recent = new ArrayList<>(months.values());
        recent.sort((a, b) -> b.period().compareTo(a.period()));
        return recent;
    }

    private boolean owes() {
        return spent.signum() != 0 || extraSpent.signum() != 0 || statement != null;
    }

    private CardMonth plus(BigDecimal moreSpent, BigDecimal moreExtraSpent, BigDecimal morePaid, BigDecimal moreExtraPaid) {
        return new CardMonth(period, closingDate, dueDate, spent.add(moreSpent), extraSpent.add(moreExtraSpent), paid.add(morePaid),
                extraPaid.add(moreExtraPaid), statement);
    }
}
