package com.finanzas.projects.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** {@code date} null = hoy; {@code status} null = POSTED. */
public record ProjectPaymentCommand(BigDecimal amount, UUID accountId, LocalDate date, UUID projectItemId, String note,
                                    String status) {
}
