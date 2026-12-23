package com.finanzas.projects.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Datos editables de un proyecto. Solo el nombre es obligatorio. */
public record ProjectDraft(String name, ProjectStatus status, BigDecimal budgetTotal, String location, String responsible,
                           LocalDate startDate, LocalDate endDate, String note) {
}
