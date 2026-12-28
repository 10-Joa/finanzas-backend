package com.finanzas.projects.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PaymentPlanRequest(@NotNull UUID accountId, UUID projectItemId,
                                 @NotEmpty @Size(max = 60) List<@NotNull @Valid Entry> payments,
                                 @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {

    public record Entry(@NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount, @NotNull LocalDate date) {
    }
}
