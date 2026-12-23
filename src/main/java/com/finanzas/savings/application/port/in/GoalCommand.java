package com.finanzas.savings.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Crear o reemplazar una meta. */
public record GoalCommand(String name, String status, BigDecimal targetAmount, String currency, LocalDate targetDate,
                          String datePrecision, BigDecimal plannedMonthly, BigDecimal expectedReturnRate, UUID linkedAccountId,
                          Integer priority) {
}
