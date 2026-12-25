package com.finanzas.recurring.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Lo que de verdad pasó con la próxima vez de una regla. {@code dueDate} dice cuál es, para que un reintento no registre
 * la siguiente. Lo que llega null sale de la regla; {@code date}, si falta, es hoy.
 */
public record RegisterOccurrenceCommand(LocalDate dueDate, LocalDate date, BigDecimal amount, UUID accountId,
                                        BigDecimal exchangeRate) {
}
