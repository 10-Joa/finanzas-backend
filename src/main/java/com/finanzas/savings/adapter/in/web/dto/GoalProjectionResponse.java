package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.GoalProjection;
import java.math.BigDecimal;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GoalProjectionResponse(BigDecimal monthly, Integer months, LocalDate estimatedDate,
                                     BigDecimal requiredMonthlyForTargetDate) {

    public static GoalProjectionResponse of(GoalProjection p) {
        return new GoalProjectionResponse(p.monthly(), p.months(), p.estimatedDate(), p.requiredMonthlyForTargetDate());
    }
}
