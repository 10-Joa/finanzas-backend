package com.finanzas.installments.adapter.in.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Cuerpo de POST /installment-plans. Los rangos y que el monto sea mayor que cero los valida el dominio. */
public record InstallmentPlanRequest(
        @NotNull UUID cardAccountId,
        @NotBlank @Size(max = 120) String description,
        @NotNull @Digits(integer = 12, fraction = 2) BigDecimal principalAmount,
        @NotNull Integer installmentsCount,
        @NotNull LocalDate firstDueDate,
        @Size(max = 20) String interestType,
        @Digits(integer = 3, fraction = 4) BigDecimal annualRate,
        UUID categoryId,
        Boolean registerPurchase,
        LocalDate purchaseDate,
        @Digits(integer = 12, fraction = 2) BigDecimal estimatedInstallment,
        @Digits(integer = 10, fraction = 8) BigDecimal exchangeRate) {
}
