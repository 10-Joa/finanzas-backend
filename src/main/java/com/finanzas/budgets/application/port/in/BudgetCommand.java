package com.finanzas.budgets.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

public record BudgetCommand(UUID categoryId, String month, BigDecimal limitAmount) {
}
