package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.SavingsGoal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Sin monto objetivo no vienen {@code targetAmount}, {@code remaining} ni {@code progressPct}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GoalResponse(UUID id, String name, String status, BigDecimal targetAmount, boolean targetFromItems, String currency, LocalDate targetDate,
                           String datePrecision, BigDecimal plannedMonthly, BigDecimal expectedReturnRate, UUID linkedAccountId,
                           int priority, String destination, String durationLabel, String motivationQuote, String coverUrl, String notes,
                           Instant achievedAt, BigDecimal saved, BigDecimal remaining, BigDecimal progressPct) {

    public static GoalResponse of(SavingsGoal g) {
        return new GoalResponse(g.id(), g.name(), g.status().name(), g.target(), g.targetFromItems(), g.currency().getCurrencyCode(), g.targetDate(),
                g.datePrecision() == null ? null : g.datePrecision().name(), g.plannedMonthly(), g.expectedReturnRate(),
                g.linkedAccountId(), g.priority(), g.profile().destination(), g.profile().durationLabel(),
                g.profile().motivationQuote(), coverUrl(g), g.profile().notes(), g.achievedAt(), g.saved(), g.remaining(), g.progressPct());
    }

    /** {@code v} cambia con cada foto, para que el cliente sepa que hay una nueva. */
    private static String coverUrl(SavingsGoal g) {
        return g.coverAssetId() == null ? null : "/api/v1/savings/goals/" + g.id() + "/cover?v=" + g.coverAssetId();
    }
}
