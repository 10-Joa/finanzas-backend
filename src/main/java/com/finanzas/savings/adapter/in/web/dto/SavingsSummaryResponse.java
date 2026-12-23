package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.application.port.in.SavingsOverview;
import com.finanzas.savings.domain.GoalStatus;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;

/** {@code currenciesWithoutRate} solo viene si alguna moneda no se pudo convertir: esas metas no están en el total. */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record SavingsSummaryResponse(BigDecimal totalSaved, long activeGoals,
                                     @JsonInclude(JsonInclude.Include.ALWAYS) List<GoalResponse> goals,
                                     List<String> currenciesWithoutRate) {

    public static SavingsSummaryResponse of(SavingsOverview o) {
        return new SavingsSummaryResponse(o.totalSaved(), o.goals().stream().filter(g -> g.status() == GoalStatus.ACTIVE).count(),
                o.goals().stream().map(GoalResponse::of).toList(),
                o.withoutRate().stream().map(Currency::getCurrencyCode).sorted().toList());
    }
}
