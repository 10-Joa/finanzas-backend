package com.finanzas.projects.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PaymentPlanCommand(UUID accountId, UUID projectItemId, List<Entry> payments, BigDecimal exchangeRate) {

    public PaymentPlanCommand(UUID accountId, UUID projectItemId, List<Entry> payments) {
        this(accountId, projectItemId, payments, null);
    }

    public record Entry(BigDecimal amount, LocalDate date) {
    }
}
