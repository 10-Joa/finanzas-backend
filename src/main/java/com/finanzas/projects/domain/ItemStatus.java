package com.finanzas.projects.domain;

import java.math.BigDecimal;

/** Estado de un trabajo según lo pagado. Nunca se guarda ni se escribe a mano. */
public enum ItemStatus {
    PENDING, PARTIAL, PAID, OVER_BUDGET;

    /** Un presupuesto 0 significa «sin presupuesto»: con algo pagado queda PAID, porque no hay nada que exceder. */
    public static ItemStatus of(BigDecimal budget, BigDecimal paid) {
        if (paid.signum() <= 0) {
            return PENDING;
        }
        if (budget.signum() == 0) {
            return PAID;
        }
        int comparison = paid.compareTo(budget);
        if (comparison < 0) {
            return PARTIAL;
        }
        return comparison == 0 ? PAID : OVER_BUDGET;
    }
}
