package com.finanzas.budgets.adapter.in.web.dto;

import com.finanzas.budgets.domain.Budget;
import java.math.BigDecimal;
import java.util.UUID;

public record BudgetResponse(UUID id, UUID categoryId, String month, BigDecimal limitAmount) {

    public static BudgetResponse of(Budget b) {
        return new BudgetResponse(b.id(), b.categoryId(), b.month().toString(), b.limitAmount());
    }
}
