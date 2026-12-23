package com.finanzas.installments.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.finanzas.installments.domain.InstallmentPlan;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** {@code annualRate} solo viene en un plan con interés. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InstallmentPlanResponse(UUID id, UUID cardAccountId, String description, BigDecimal principalAmount,
                                      int installmentsCount, String interestType, BigDecimal annualRate,
                                      LocalDate firstDueDate, String status, BigDecimal pendingPrincipal,
                                      List<InstallmentResponse> installments) {

    public static InstallmentPlanResponse of(InstallmentPlan p) {
        return new InstallmentPlanResponse(p.id(), p.cardAccountId(), p.description(), p.principal().amount(),
                p.installments().size(), p.interestType().name(), p.annualRate(), p.firstDueDate(), p.status().name(),
                p.pendingPrincipal().amount(), p.installments().stream().map(InstallmentResponse::of).toList());
    }
}
