package com.finanzas.savings.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record GoalItemRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
        Integer sortOrder) {
}
