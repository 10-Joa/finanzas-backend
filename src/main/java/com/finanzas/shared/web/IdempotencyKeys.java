package com.finanzas.shared.web;

import com.finanzas.shared.domain.ValidationException;

/** La cabecera {@code Idempotency-Key} que envía un cliente. */
public final class IdempotencyKeys {

    private IdempotencyKeys() {
    }

    /** Rechaza las que usa el propio servidor: con una de ellas, una regla recurrente creería haber generado ya su movimiento. */
    public static String fromClient(String header) {
        if (header != null && (header.strip().startsWith("rule:") || header.strip().startsWith("installment-"))) {
            throw new ValidationException("Idempotency-Key", "Esa clave está reservada; usa otra, por ejemplo un UUID");
        }
        return header;
    }
}
