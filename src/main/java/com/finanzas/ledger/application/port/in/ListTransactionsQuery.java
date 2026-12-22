package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Consultar movimientos. Rol mínimo: VIEWER. */
public interface ListTransactionsQuery {

    /** Del más reciente al más antiguo (fecha, luego creación, luego id); no incluye los borrados. */
    Mono<TransactionPage> list(WorkspaceAccess access, TransactionQuery query);

    Mono<Transaction> get(WorkspaceAccess access, UUID transactionId);
}
