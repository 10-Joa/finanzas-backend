package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.util.List;

/** {@code custom} es null si no se pidió un plazo libre. */
public record TermOptions(BigDecimal remaining, BigDecimal averageMonthly, List<TermOption> options, TermOption custom) {
}
