package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Cómo otros módulos registran dinero: SIEMPRE a través de ledger, que es el único dueño de los movimientos y de sus
 * reglas (monedas, tipos de cambio, categorías, saldos). Exige rol EDITOR en el espacio de {@code access}.
 */
public interface LedgerFacade {

    /** Registro general; {@code idempotencyKey} (opcional) evita duplicar un reintento. */
    Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction transaction, String idempotencyKey);

    /**
     * Registra un movimiento que la persona dejó programado (regla recurrente, cuota). Igual que
     * {@link #registerTransaction}, pero acepta una categoría que se archivó DESPUÉS de programarlo: archivarla la quita
     * de los selectores, no detiene lo ya programado.
     */
    Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction transaction, String idempotencyKey);

    /**
     * Comprueba que se puede programar dinero con esa cuenta y esa categoría: existen en el espacio, no están archivadas
     * (400 VALIDATION_ERROR) y la categoría es del tipo indicado (422 CATEGORY_KIND_MISMATCH).
     *
     * @param currentCategoryId la que ya tenía lo que se edita (null al crear): se acepta aunque esté archivada
     */
    Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId);

    /** Atajo: un egreso (el paso de proyectos y de cuotas lo usan). {@code status} null = POSTED. */
    default Mono<RegisteredTransaction> registerExpense(WorkspaceAccess access, LocalDate date, BigDecimal amount,
                                                        UUID accountId, UUID categoryId, String note, UUID projectId,
                                                        UUID projectItemId, String status, String idempotencyKey) {
        return registerTransaction(access, new NewTransaction("EXPENSE", date, amount, accountId, null, null, null,
                categoryId, note, projectId, projectItemId, status), idempotencyKey);
    }

    /** Atajo: una transferencia entre cuentas propias (pago de tarjeta, aporte a una meta de ahorro). */
    default Mono<RegisteredTransaction> registerTransfer(WorkspaceAccess access, LocalDate date, BigDecimal amount,
                                                         UUID accountId, UUID toAccountId, BigDecimal toAmount,
                                                         String note, String status, String idempotencyKey) {
        return registerTransaction(access, new NewTransaction("TRANSFER", date, amount, accountId, toAccountId, toAmount,
                null, null, note, null, null, status), idempotencyKey);
    }
}
