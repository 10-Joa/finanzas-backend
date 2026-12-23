package com.finanzas.budgets.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record BudgetRequest(@NotNull(message = "La categoría es obligatoria") UUID categoryId,
                            @NotBlank(message = "El mes es obligatorio") String month,
                            @NotNull(message = "El límite es obligatorio") BigDecimal limitAmount) {
}
