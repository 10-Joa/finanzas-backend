package com.finanzas.installments.domain;

import com.finanzas.shared.domain.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Lo que pide la persona para crear un plan, antes de comprobar las reglas. {@code estimatedInstallment} (opcional) es la
 * cuota aproximada que dio el banco, para quien no conoce la tasa.
 */
public record PlanDraft(UUID cardAccountId, String description, Money principal, Integer installmentsCount,
                        InterestType interestType, BigDecimal annualRate, LocalDate firstDueDate, Money estimatedInstallment) {
}
