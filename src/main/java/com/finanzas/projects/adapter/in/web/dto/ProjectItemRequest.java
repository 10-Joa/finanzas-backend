package com.finanzas.projects.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Solo {@code name} es obligatorio. */
public record ProjectItemRequest(
        @NotBlank @Size(max = 120) String name,
        UUID areaId,
        @Digits(integer = 12, fraction = 2) BigDecimal budgetAmount,
        LocalDate startDate,
        LocalDate endDate,
        Integer sortOrder) {
}
