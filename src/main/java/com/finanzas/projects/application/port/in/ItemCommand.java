package com.finanzas.projects.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ItemCommand(String name, UUID areaId, BigDecimal budgetAmount, LocalDate startDate, LocalDate endDate,
                          Integer sortOrder) {
}
