package com.finanzas.projects.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Datos editables de un trabajo. Solo el nombre es obligatorio. */
public record ItemDraft(String name, UUID areaId, BigDecimal budgetAmount, LocalDate startDate, LocalDate endDate,
                        Integer sortOrder) {
}
