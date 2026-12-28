package com.finanzas.projects.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** {@code date} null = hoy; {@code status} null = POSTED; {@code exchangeRate} null = el último guardado. */
public record ProjectPaymentCommand(BigDecimal amount, UUID accountId, LocalDate date, UUID projectItemId, String note,
                                    String status, BigDecimal exchangeRate) {

    public ProjectPaymentCommand(BigDecimal amount, UUID accountId, LocalDate date, UUID projectItemId, String note, String status) {
        this(amount, accountId, date, projectItemId, note, status, null);
    }
}
