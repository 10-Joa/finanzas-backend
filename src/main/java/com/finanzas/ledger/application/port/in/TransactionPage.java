package com.finanzas.ledger.application.port.in;

import com.finanzas.ledger.domain.Transaction;
import java.util.List;

/** Una página de movimientos; {@code nextCursor} es null cuando ya no hay más. */
public record TransactionPage(List<Transaction> items, String nextCursor) {
}
