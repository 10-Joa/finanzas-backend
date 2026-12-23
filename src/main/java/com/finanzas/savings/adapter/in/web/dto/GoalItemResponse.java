package com.finanzas.savings.adapter.in.web.dto;

import com.finanzas.savings.domain.GoalItem;
import java.math.BigDecimal;
import java.util.UUID;

public record GoalItemResponse(UUID id, String name, BigDecimal amount, int sortOrder) {

    public static GoalItemResponse of(GoalItem i) {
        return new GoalItemResponse(i.id(), i.name(), i.amount(), i.sortOrder());
    }
}
