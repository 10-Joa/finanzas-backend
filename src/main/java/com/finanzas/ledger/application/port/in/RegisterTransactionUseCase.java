package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Transaction;
import reactor.core.publisher.Mono;

/** Registra un ingreso, egreso o transferencia. Rol mínimo: EDITOR. */
public interface RegisterTransactionUseCase {

    /**
     * {@code idempotencyKey} (opcional, cabecera Idempotency-Key): un reintento con la misma clave y el mismo cuerpo
     * devuelve el movimiento original sin duplicarlo; con otro cuerpo, 409 IDEMPOTENCY_KEY_REUSED.
     */
    Mono<Transaction> register(WorkspaceAccess access, TransactionCommand command, String idempotencyKey);

    /** Un movimiento programado antes (regla recurrente, cuota): acepta que su categoría se haya archivado después. */
    Mono<Transaction> registerScheduled(WorkspaceAccess access, TransactionCommand command, String idempotencyKey);
}
