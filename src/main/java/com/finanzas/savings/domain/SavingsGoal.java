package com.finanzas.savings.domain;

import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.UUID;

/**
 * Una meta de ahorro. {@code manualTarget} es el monto escrito a mano; {@code itemsTotal} (suma de sus rubros) y
 * {@code saved} (suma de sus aportes) se calculan al leer.
 */
public record SavingsGoal(UUID id, WorkspaceId workspaceId, String name, GoalStatus status, BigDecimal manualTarget,
                          Currency currency, LocalDate targetDate, DatePrecision datePrecision, BigDecimal plannedMonthly,
                          BigDecimal expectedReturnRate, UUID linkedAccountId, int priority, GoalProfile profile,
                          Instant achievedAt, BigDecimal itemsTotal, BigDecimal saved, UUID coverAssetId) {

    private static final BigDecimal MAX_RATE = BigDecimal.TEN;
    private static final int RATE_SCALE = 4;
    private static final int MAX_PRIORITY = 1000;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** @param base moneda del espacio, para una meta sin moneda propia */
    public static SavingsGoal create(WorkspaceId workspaceId, GoalDraft draft, Currency base, Instant now) {
        Currency currency = draft.currency() == null ? base : draft.currency();
        BigDecimal zero = Money.zero(currency).amount();
        return new SavingsGoal(UUID.randomUUID(), workspaceId, null, GoalStatus.IDEA, null, currency, null, null, null, null,
                null, 0, GoalProfile.EMPTY, null, zero, zero, null).revise(draft, now);
    }

    /**
     * Reemplaza los datos. El estado, la moneda y la prioridad que no se envíen se conservan. Sin monto, la meta pasa a
     * valer la suma de sus rubros.
     */
    public SavingsGoal revise(GoalDraft d, Instant now) {
        GoalStatus newStatus = d.status() == null ? status : d.status();
        Currency newCurrency = d.currency() == null ? currency : d.currency();
        BigDecimal target = Inputs.positive("targetAmount", d.targetAmount(), newCurrency);
        DatePrecision precision = d.targetDate() == null ? null
                : d.datePrecision() == null ? DatePrecision.DAY : d.datePrecision();
        return new SavingsGoal(id, workspaceId, Inputs.name(d.name()), newStatus, target, newCurrency,
                precision == DatePrecision.MONTH ? d.targetDate().withDayOfMonth(1) : d.targetDate(), precision,
                Inputs.positive("plannedMonthly", d.plannedMonthly(), newCurrency), rate(d.expectedReturnRate()),
                d.linkedAccountId(), priority(d.priority()), profile, achievedAt(newStatus, now), itemsTotal, saved,
                coverAssetId);
    }

    public SavingsGoal withProfile(GoalProfile newProfile) {
        return new SavingsGoal(id, workspaceId, name, status, manualTarget, currency, targetDate, datePrecision, plannedMonthly,
                expectedReturnRate, linkedAccountId, priority, newProfile, achievedAt, itemsTotal, saved,
                coverAssetId);
    }

    /** El monto que puso la persona: los rubros son partes de él. Sin monto, su suma; null si la meta es solo una idea. */
    public BigDecimal target() {
        return targetFromItems() ? itemsTotal : manualTarget;
    }

    /** Si el monto objetivo sale de sumar los rubros, porque la persona no puso ninguno. */
    public boolean targetFromItems() {
        return manualTarget == null && itemsTotal.signum() > 0;
    }

    /** Lo que falta, nunca negativo; null sin monto objetivo. */
    public BigDecimal remaining() {
        return target() == null ? null : target().subtract(saved).max(Money.zero(currency).amount());
    }

    /** Porcentaje con un decimal; pasa de 100 si se ahorró de más; null sin monto objetivo. */
    public BigDecimal progressPct() {
        return target() == null ? null : saved.multiply(HUNDRED).divide(target(), 1, RoundingMode.HALF_UP);
    }

    private Instant achievedAt(GoalStatus newStatus, Instant now) {
        if (newStatus != GoalStatus.ACHIEVED) {
            return null;
        }
        return status == GoalStatus.ACHIEVED && achievedAt != null ? achievedAt : now.truncatedTo(ChronoUnit.MICROS);
    }

    private int priority(Integer value) {
        if (value == null) {
            return priority;
        }
        if (value < 0 || value > MAX_PRIORITY) {
            throw new ValidationException("priority", "La prioridad va de 0 (sin prioridad) a " + MAX_PRIORITY);
        }
        return value;
    }

    private static BigDecimal rate(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0 || value.compareTo(MAX_RATE) > 0) {
            throw new ValidationException("expectedReturnRate", "El rendimiento va como decimal: 0.05 es 5 %");
        }
        return value.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }
}
