package com.finanzas.ledger.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lo que hace que dos movimientos parezcan el mismo al importar: fecha, monto y nota. */
public record MovementKey(LocalDate date, BigDecimal amount, String note) {

    public MovementKey {
        amount = amount.stripTrailingZeros();
        note = note == null ? "" : note.strip();
    }

    public static MovementKey of(Transaction t) {
        return new MovementKey(t.date(), t.amount().amount(), t.note());
    }
}
