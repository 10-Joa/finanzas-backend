package com.finanzas.ledger.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Un módulo que crea movimientos junto con algo suyo (el pago de una cuota, el aporte de una meta) lo implementa para
 * reconocerlos: si uno se borra, no se puede restaurar por su cuenta, porque lo otro ya cambió.
 */
public interface TransactionOwner {

    /** @param idempotencyKey la clave con la que se registró, o null */
    Mono<Boolean> owns(WorkspaceId workspaceId, UUID transactionId, String idempotencyKey);
}
