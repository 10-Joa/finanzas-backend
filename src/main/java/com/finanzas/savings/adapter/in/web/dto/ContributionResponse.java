package com.finanzas.savings.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.savings.domain.Contribution;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContributionResponse(UUID id, LocalDate date, BigDecimal amount, String note, UUID transactionId) {

    public static ContributionResponse of(Contribution c) {
        return new ContributionResponse(c.id(), c.date(), c.amount(), c.note(), c.transactionId());
    }
}
