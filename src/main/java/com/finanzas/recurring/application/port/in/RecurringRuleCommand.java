package com.finanzas.recurring.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Datos para crear o editar una regla. {@code estimated} y {@code active} son opcionales: al crear valen false y true;
 * al editar, si no llegan, se conservan. Va {@code dayOfMonth} o {@code dayOfWeek}, no los dos.
 */
public record RecurringRuleCommand(String name, String type, BigDecimal amount, UUID accountId, UUID categoryId,
                                   Integer dayOfMonth, String dayOfWeek, LocalDate startDate, LocalDate endDate,
                                   Boolean estimated, Boolean active) {
}
