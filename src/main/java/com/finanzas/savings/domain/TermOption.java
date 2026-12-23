package com.finanzas.savings.domain;

import java.math.BigDecimal;

public record TermOption(BigDecimal years, BigDecimal requiredMonthly, boolean reachable) {
}
