package com.finanzas.savings.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Solo {@code name} es obligatorio. */
public record GoalRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 20) String status,
        @Digits(integer = 12, fraction = 2) BigDecimal targetAmount,
        @Size(max = 3) String currency,
        LocalDate targetDate,
        @Size(max = 10) String datePrecision,
        @Digits(integer = 12, fraction = 2) BigDecimal plannedMonthly,
        @Digits(integer = 3, fraction = 4) BigDecimal expectedReturnRate,
        UUID linkedAccountId,
        Integer priority) {
}
