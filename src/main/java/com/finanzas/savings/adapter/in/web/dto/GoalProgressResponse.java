package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.GoalProgress;
import java.math.BigDecimal;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GoalProgressResponse(BigDecimal saved, BigDecimal remaining, BigDecimal progressPct, BigDecimal averageMonthly,
                                   Integer monthsToGoal, LocalDate estimatedDate, BigDecimal requiredMonthly, Boolean onTrack) {

    public static GoalProgressResponse of(GoalProgress p) {
        return new GoalProgressResponse(p.saved(), p.remaining(), p.progressPct(), p.averageMonthly(), p.monthsToGoal(),
                p.estimatedDate(), p.requiredMonthly(), p.onTrack());
    }
}
