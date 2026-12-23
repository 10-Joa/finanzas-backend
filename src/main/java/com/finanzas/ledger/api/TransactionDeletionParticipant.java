package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Un módulo que guarda el estado de algo pagado con un movimiento lo implementa para corregirlo cuando ese movimiento se
 * borra. Corre dentro de la misma transacción que el borrado: o cambian las dos cosas o ninguna.
 */
public interface TransactionDeletionParticipant {

    Mono<Void> onTransactionDeleted(WorkspaceAccess access, UUID transactionId);
}
