package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.util.UUID;

/** Lo aportado a una meta en unas fechas, menos lo retirado, en su moneda. */
public record GoalTotal(UUID goalId, BigDecimal amount) {
}
