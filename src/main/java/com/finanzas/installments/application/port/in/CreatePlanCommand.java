package com.finanzas.installments.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** {@code categoryId}, {@code purchaseDate} y {@code exchangeRate} solo se usan con {@code registerPurchase}; sin fecha, la compra es de hoy. */
public record CreatePlanCommand(UUID cardAccountId, String description, BigDecimal principalAmount, Integer installmentsCount,
                                String interestType, BigDecimal annualRate, LocalDate firstDueDate, boolean registerPurchase,
                                UUID categoryId, LocalDate purchaseDate, BigDecimal estimatedInstallment, BigDecimal exchangeRate) {

    public CreatePlanCommand(UUID cardAccountId, String description, BigDecimal principalAmount, Integer installmentsCount, String interestType,
                             BigDecimal annualRate, LocalDate firstDueDate, boolean registerPurchase, UUID categoryId, LocalDate purchaseDate,
                             BigDecimal estimatedInstallment) {
        this(cardAccountId, description, principalAmount, installmentsCount, interestType, annualRate, firstDueDate, registerPurchase, categoryId,
                purchaseDate, estimatedInstallment, null);
    }
}
