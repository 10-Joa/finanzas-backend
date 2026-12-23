package com.finanzas.projects.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Solo {@code name} es obligatorio. */
public record ProjectRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 20) String status,
        @Digits(integer = 12, fraction = 2) BigDecimal budgetTotal,
        @Size(max = 120) String location,
        @Size(max = 120) String responsible,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 500) String note) {
}
