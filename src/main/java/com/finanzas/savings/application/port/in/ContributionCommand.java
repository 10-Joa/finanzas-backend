package com.finanzas.savings.application.port.in;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Con {@code fromAccountId} y {@code toAccountId} es una transferencia real en ese sentido, también en un retiro.
 * {@code exchangeRate}: unidades de la otra cuenta por 1 de la moneda de la meta; null = el último guardado.
 */
public record ContributionCommand(BigDecimal amount, LocalDate date, String note, UUID fromAccountId, UUID toAccountId,
                                  BigDecimal exchangeRate) {
}
