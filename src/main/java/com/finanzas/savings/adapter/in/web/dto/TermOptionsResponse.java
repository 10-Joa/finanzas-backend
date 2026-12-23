package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.TermOption;
import com.finanzas.savings.domain.TermOptions;
import java.math.BigDecimal;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TermOptionsResponse(BigDecimal remaining, BigDecimal averageMonthly, List<Option> options, Option custom) {

    public record Option(BigDecimal years, BigDecimal requiredMonthly, boolean reachable) {

        static Option of(TermOption o) {
            return o == null ? null : new Option(o.years(), o.requiredMonthly(), o.reachable());
        }
    }

    public static TermOptionsResponse of(TermOptions t) {
        return new TermOptionsResponse(t.remaining(), t.averageMonthly(), t.options().stream().map(Option::of).toList(),
                Option.of(t.custom()));
    }
}
