package com.finanzas.ledger.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Lo que la persona pidió registrar, con las cuentas y la categoría ya cargadas (null si no aplican). Todavía no es un
 * movimiento: {@link Transaction#register} y {@link Transaction#revise} comprueban las reglas y lo convierten en uno.
 */
public record TransactionDraft(TransactionType type, TransactionStatus status, LocalDate date, BigDecimal amount,
                               Account account, Account toAccount, BigDecimal toAmount, BigDecimal exchangeRate,
                               Category category, String note, UUID projectId, UUID projectItemId) {
}
