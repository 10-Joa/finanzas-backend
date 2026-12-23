package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Rendimiento anual r: i = (1 + r)^(1/12) − 1 al mes. Con un aporte a, los meses son ln(1 + falta·i/a) / ln(1 + i).
 * El rendimiento se calcula solo sobre los aportes futuros, no sobre lo ya ahorrado: la estimación es prudente.
 */
final class CompoundProjection implements ProjectionStrategy {

    /** Absorbe el error de los decimales binarios: 12.0000000001 meses son 12, no 13. */
    private static final double NOISE = 1e-9;
    private static final int SCALE = 6;

    private final double annualRate;

    CompoundProjection(BigDecimal annualRate) {
        this.annualRate = annualRate.doubleValue();
    }

    @Override
    public Integer months(BigDecimal remaining, BigDecimal monthly) {
        double months = Math.log1p(remaining.doubleValue() * monthlyRate() / monthly.doubleValue()) * 12 / Math.log1p(annualRate);
        double rounded = Math.ceil(months - NOISE);
        return rounded > MAX_MONTHS ? null : (int) rounded;
    }

    @Override
    public BigDecimal requiredMonthly(BigDecimal remaining, BigDecimal months) {
        double growth = Math.expm1(Math.log1p(annualRate) * months.doubleValue() / 12);
        return BigDecimal.valueOf(remaining.doubleValue() * monthlyRate() / growth).setScale(SCALE, RoundingMode.HALF_UP);
    }

    private double monthlyRate() {
        return Math.expm1(Math.log1p(annualRate) / 12);
    }
}
