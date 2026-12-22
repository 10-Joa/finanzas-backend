package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Edita un movimiento (reemplaza sus datos pasando de nuevo por todas las reglas). Rol mínimo: EDITOR. */
public interface UpdateTransactionUseCase {

    Mono<Transaction> update(WorkspaceAccess access, UUID transactionId, TransactionCommand command);
}
