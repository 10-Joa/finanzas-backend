package com.finanzas.recurring.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;

/** Los datos editables de una regla, tal como los pide la persona y antes de comprobar las reglas de negocio. */
public record RuleDraft(String name, RuleType type, BigDecimal amount, boolean estimated, UUID accountId, UUID categoryId,
                        Integer dayOfMonth, DayOfWeek dayOfWeek, LocalDate startDate, LocalDate endDate, boolean active) {

    /** Comprueba que haya un día del mes o uno de la semana. */
    public Schedule schedule() {
        return new Schedule(dayOfMonth, dayOfWeek);
    }
}
