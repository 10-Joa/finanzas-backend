package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Avance de una meta. Lo que no se puede calcular (sin monto, sin fecha o sin ritmo) es null. */
public record GoalProgress(BigDecimal saved, BigDecimal remaining, BigDecimal progressPct, BigDecimal averageMonthly,
                           Integer monthsToGoal, LocalDate estimatedDate, BigDecimal requiredMonthly, Boolean onTrack) {
}
