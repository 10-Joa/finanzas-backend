package com.finanzas.savings.application.port.in;

import com.finanzas.savings.domain.SavingsGoal;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;

/** {@code totalSaved} va en la moneda base; las metas en {@code withoutRate} no se pudieron convertir y no suman. */
public record SavingsOverview(BigDecimal totalSaved, List<Currency> withoutRate, List<SavingsGoal> goals) {
}
