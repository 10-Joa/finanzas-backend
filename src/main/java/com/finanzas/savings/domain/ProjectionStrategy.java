package com.finanzas.savings.domain;

import java.math.BigDecimal;

/** Cómo crece el ahorro: sin rendimiento o con interés compuesto mensual. */
interface ProjectionStrategy {

    /** Más de cien años no es un plan: se responde «no se alcanza». */
    int MAX_MONTHS = 1200;

    /** Meses, redondeados hacia arriba, para juntar {@code remaining}; null si pasan de {@link #MAX_MONTHS}. */
    Integer months(BigDecimal remaining, BigDecimal monthly);

    /** Aporte mensual para juntar {@code remaining} en {@code months}, sin redondear. */
    BigDecimal requiredMonthly(BigDecimal remaining, BigDecimal months);

    static ProjectionStrategy of(BigDecimal annualRate) {
        return annualRate == null || annualRate.signum() == 0 ? new SimpleProjection() : new CompoundProjection(annualRate);
    }
}
