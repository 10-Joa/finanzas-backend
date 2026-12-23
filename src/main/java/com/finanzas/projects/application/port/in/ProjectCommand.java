package com.finanzas.projects.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Crear o reemplazar un proyecto. {@code status} vacío: IDEA al crear; el que tenía al editar. */
public record ProjectCommand(String name, String status, BigDecimal budgetTotal, String location, String responsible,
                             LocalDate startDate, LocalDate endDate, String note) {
}
