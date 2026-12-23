package com.finanzas.savings.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;

/** Datos editables de una meta. Solo el nombre es obligatorio. */
public record GoalDraft(String name, GoalStatus status, BigDecimal targetAmount, Currency currency, LocalDate targetDate,
                        DatePrecision datePrecision, BigDecimal plannedMonthly, BigDecimal expectedReturnRate,
                        UUID linkedAccountId, Integer priority) {
}
