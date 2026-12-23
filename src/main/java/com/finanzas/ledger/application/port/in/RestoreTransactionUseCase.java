package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Recupera un movimiento borrado. Rol mínimo: EDITOR. */
public interface RestoreTransactionUseCase {

    Mono<Transaction> restore(WorkspaceAccess access, UUID transactionId);
}
