package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Elimina un movimiento: deja de contar en saldos y reportes pero se conserva (papelera). Rol mínimo: EDITOR. */
public interface DeleteTransactionUseCase {

    Mono<Void> delete(WorkspaceAccess access, UUID transactionId);
}
