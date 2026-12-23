package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.GoalPlace;
import java.math.BigDecimal;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GoalPlaceResponse(UUID id, String name, String note, BigDecimal estimatedCost, boolean visited, int sortOrder) {

    public static GoalPlaceResponse of(GoalPlace p) {
        return new GoalPlaceResponse(p.id(), p.name(), p.note(), p.estimatedCost(), p.visited(), p.sortOrder());
    }
}
