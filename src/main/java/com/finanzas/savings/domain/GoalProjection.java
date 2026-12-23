package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** {@code months} y {@code estimatedDate} son null si con ese aporte se tardaría más de cien años. */
public record GoalProjection(BigDecimal monthly, Integer months, LocalDate estimatedDate, BigDecimal requiredMonthlyForTargetDate) {
}
