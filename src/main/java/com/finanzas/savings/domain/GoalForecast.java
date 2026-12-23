package com.finanzas.savings.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Las cuentas hacia adelante de una meta: avance, simulador y opciones por plazo. */
public final class GoalForecast {

    private static final int AVERAGE_MONTHS = 6;
    private static final List<Integer> TERMS = List.of(1, 2, 3, 5, 7, 10, 15);
    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);
    private static final BigDecimal MIN_YEARS = new BigDecimal("0.1");
    private static final BigDecimal MAX_YEARS = BigDecimal.valueOf(100);
    private static final BigDecimal MIN_MONTHLY = new BigDecimal("0.01");
    private static final BigDecimal MAX_MONTHLY = new BigDecimal("999999999999.99");

    private final SavingsGoal goal;
    private final BigDecimal averageMonthly;
    private final LocalDate today;
    private final ProjectionStrategy projection;

    /** @param recentContributions suma de los aportes desde {@link #averageSince} */
    public GoalForecast(SavingsGoal goal, BigDecimal recentContributions, LocalDate today) {
        this.goal = goal;
        this.averageMonthly = recentContributions.divide(BigDecimal.valueOf(AVERAGE_MONTHS), decimals(), RoundingMode.HALF_UP);
        this.today = today;
        this.projection = ProjectionStrategy.of(goal.expectedReturnRate());
    }

    /** Primer día de la ventana del promedio: el mes en curso y los cinco anteriores. */
    public static LocalDate averageSince(LocalDate today) {
        return today.withDayOfMonth(1).minusMonths(AVERAGE_MONTHS - 1);
    }

    public GoalProgress progress() {
        BigDecimal remaining = goal.remaining();
        BigDecimal pace = goal.plannedMonthly() != null ? goal.plannedMonthly() : averageMonthly;
        Integer months = remaining == null ? null : months(remaining, pace);
        BigDecimal required = remaining == null ? null : requiredForTargetDate(remaining);
        return new GoalProgress(goal.saved(), remaining, goal.progressPct(), averageMonthly, months, dateIn(months), required,
                required == null ? null : covers(required) && (required.signum() == 0 || !overdue()));
    }

    /** ¿Cuánto tardo aportando {@code monthly} al mes? */
    public GoalProjection simulate(BigDecimal monthly) {
        if (monthly.compareTo(MIN_MONTHLY) < 0 || monthly.compareTo(MAX_MONTHLY) > 0) {
            throw new ValidationException("monthly", "El aporte mensual debe ser mayor que cero");
        }
        BigDecimal remaining = requireTarget();
        BigDecimal clean = new Money(monthly, goal.currency()).amount();
        Integer months = months(remaining, clean);
        return new GoalProjection(clean, months, dateIn(months), requiredForTargetDate(remaining));
    }

    /** @param years plazo libre; null si no se pide */
    public TermOptions terms(BigDecimal years) {
        if (years != null && (years.compareTo(MIN_YEARS) < 0 || years.compareTo(MAX_YEARS) > 0)) {
            throw new ValidationException("years", "El plazo va de 0.1 a 100 años");
        }
        BigDecimal remaining = requireTarget();
        return new TermOptions(remaining, averageMonthly,
                TERMS.stream().map(term -> option(remaining, BigDecimal.valueOf(term))).toList(),
                years == null ? null : option(remaining, years));
    }

    private TermOption option(BigDecimal remaining, BigDecimal years) {
        BigDecimal required = required(remaining, years.multiply(MONTHS_PER_YEAR));
        return new TermOption(years, required, covers(required));
    }

    private Integer months(BigDecimal remaining, BigDecimal pace) {
        if (remaining.signum() == 0) {
            return 0;
        }
        return pace.signum() > 0 ? projection.months(remaining, pace) : null;
    }

    /** Null sin fecha objetivo. En el último mes, o con la fecha ya pasada, hace falta todo lo que queda. */
    private BigDecimal requiredForTargetDate(BigDecimal remaining) {
        if (goal.targetDate() == null) {
            return null;
        }
        long months = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(goal.targetDate()));
        return required(remaining, BigDecimal.valueOf(Math.max(1, months)));
    }

    /** Hacia arriba, para que aportando esa cantidad se llegue de verdad; si falta algo, al menos un céntimo. */
    private BigDecimal required(BigDecimal remaining, BigDecimal months) {
        BigDecimal cent = BigDecimal.ONE.movePointLeft(decimals());
        return projection.requiredMonthly(remaining, months).setScale(decimals(), RoundingMode.CEILING)
                .max(remaining.signum() == 0 ? remaining : cent);
    }

    private boolean overdue() {
        LocalDate target = goal.targetDate();
        return goal.datePrecision() == DatePrecision.MONTH ? YearMonth.from(target).isBefore(YearMonth.from(today))
                : target.isBefore(today);
    }

    private boolean covers(BigDecimal required) {
        return required.signum() == 0 || averageMonthly.compareTo(required) >= 0;
    }

    private LocalDate dateIn(Integer months) {
        return months == null ? null : today.withDayOfMonth(1).plusMonths(months);
    }

    private BigDecimal requireTarget() {
        if (goal.target() == null) {
            throw new BusinessRuleException("GOAL_NO_TARGET", "La meta no tiene monto objetivo");
        }
        return goal.remaining();
    }

    private int decimals() {
        return Money.zero(goal.currency()).amount().scale();
    }
}
