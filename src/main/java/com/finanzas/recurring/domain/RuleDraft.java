package com.finanzas.recurring.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Los datos editables de una regla, tal como los pide la persona y antes de comprobar las reglas de negocio. */
public record RuleDraft(String name, RuleType type, BigDecimal amount, boolean estimated, UUID accountId, UUID categoryId,
                        Integer dayOfMonth, LocalDate startDate, LocalDate endDate, boolean active) {
}
