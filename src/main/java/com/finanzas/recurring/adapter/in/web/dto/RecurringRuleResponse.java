package com.finanzas.recurring.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;

/** {@code endDate} falta si la regla no termina; {@code nextRun}, si está en pausa o ya terminó. Viene el día del mes o el de la semana. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RecurringRuleResponse(UUID id, String name, String type, BigDecimal amount,
                                    @JsonProperty("isEstimated") boolean isEstimated, UUID accountId, UUID categoryId,
                                    Integer dayOfMonth, DayOfWeek dayOfWeek, LocalDate startDate, LocalDate endDate, boolean active, LocalDate nextRun) {
}
