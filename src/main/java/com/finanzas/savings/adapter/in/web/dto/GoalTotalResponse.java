package com.finanzas.savings.adapter.in.web.dto;

import com.finanzas.savings.domain.GoalTotal;
import java.math.BigDecimal;
import java.util.UUID;

public record GoalTotalResponse(UUID goalId, BigDecimal amount) {

    public static GoalTotalResponse of(GoalTotal total) {
        return new GoalTotalResponse(total.goalId(), total.amount());
    }
}
