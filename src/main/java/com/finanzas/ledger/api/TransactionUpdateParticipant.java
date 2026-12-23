package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import reactor.core.publisher.Mono;

/**
 * Como {@link TransactionDeletionParticipant}, para cuando se corrige un movimiento: el módulo actualiza lo suyo o, si el
 * cambio no tiene sentido para él, lo rechaza con un error y no se guarda nada.
 */
public interface TransactionUpdateParticipant {

    /** @param movement el movimiento como queda después de la edición */
    Mono<Void> onTransactionUpdated(WorkspaceAccess access, RegisteredTransaction movement);
}
