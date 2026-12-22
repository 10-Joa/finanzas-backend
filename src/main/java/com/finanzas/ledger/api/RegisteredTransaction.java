package com.finanzas.ledger.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Lo que ledger devuelve a otro módulo tras registrar un movimiento. */
public record RegisteredTransaction(UUID id, String type, String status, LocalDate date, BigDecimal amount,
                                    String currency, BigDecimal amountBase) {
}
