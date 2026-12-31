package com.finanzas.recurring.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Cuerpo de POST y PUT /recurring-rules. El tipo, el día, las fechas y que el monto sea mayor que cero los valida el dominio. */
public record RecurringRuleRequest(
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 20) String type,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull UUID accountId,
        @NotNull UUID categoryId,
        @Min(1) @Max(31) Integer dayOfMonth,
        @Size(max = 20) String dayOfWeek,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        Boolean isEstimated,
        Boolean active) {
}
