package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.DateRange;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Filtros de la lista de movimientos (todos opcionales y combinados con «y»). {@code from} y {@code to} incluyen ambos extremos.
 * {@code extraAccountId} es la segunda moneda de la tarjeta {@code accountId}: salen los movimientos de las dos.
 */
public record TransactionFilter(LocalDate from, LocalDate to, UUID accountId, UUID extraAccountId, UUID categoryId, UUID projectId,
                                TransactionType type, TransactionStatus status) {

    public TransactionFilter {
        if (from != null && to != null) {
            new DateRange(from, to);   // lanza INVALID_RANGE (422) si to es anterior a from
        }
    }

    public static TransactionFilter none() {
        return new TransactionFilter(null, null, null, null, null, null, null, null);
    }
}
