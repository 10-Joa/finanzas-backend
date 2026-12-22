package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Confirma un movimiento pendiente (PLANNED a POSTED). Rol mínimo: EDITOR. */
public interface ConfirmTransactionUseCase {

    Mono<Transaction> confirm(WorkspaceAccess access, UUID transactionId);
}
