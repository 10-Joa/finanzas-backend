package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class SimpleProjection implements ProjectionStrategy {

    private static final int SCALE = 10;

    @Override
    public Integer months(BigDecimal remaining, BigDecimal monthly) {
        BigDecimal months = remaining.divide(monthly, 0, RoundingMode.CEILING);
        return months.compareTo(BigDecimal.valueOf(MAX_MONTHS)) > 0 ? null : months.intValueExact();
    }

    @Override
    public BigDecimal requiredMonthly(BigDecimal remaining, BigDecimal months) {
        return remaining.divide(months, SCALE, RoundingMode.HALF_UP);
    }
}
