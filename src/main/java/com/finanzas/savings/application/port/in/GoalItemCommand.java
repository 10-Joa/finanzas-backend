package com.finanzas.savings.application.port.in;

import java.math.BigDecimal;

public record GoalItemCommand(String name, BigDecimal amount, Integer sortOrder) {
}
