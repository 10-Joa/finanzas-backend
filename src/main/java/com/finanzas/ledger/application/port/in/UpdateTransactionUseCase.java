package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Edita un movimiento (reemplaza sus datos pasando de nuevo por todas las reglas). Rol mínimo: EDITOR. */
public interface UpdateTransactionUseCase {

    /** {@code version}: la que tenía al abrirlo; si ya no es esa, 409 TRANSACTION_CHANGED. Con null no se comprueba. */
    Mono<Transaction> update(WorkspaceAccess access, UUID transactionId, TransactionCommand command, Integer version);

    default Mono<Transaction> update(WorkspaceAccess access, UUID transactionId, TransactionCommand command) {
        return update(access, transactionId, command, null);
    }
}
