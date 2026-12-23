package com.finanzas.savings.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record GoalPlaceRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String note,
        @Digits(integer = 12, fraction = 2) BigDecimal estimatedCost,
        Boolean visited,
        Integer sortOrder) {
}
