package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import reactor.core.publisher.Flux;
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
     * Lo programado cambió: sus movimientos sin confirmar (los de clave {@code keyPrefix}…) toman los datos nuevos, menos lo que
     * la persona corrigió a mano. La fecha no cambia, y los confirmados no se tocan. Va en la transacción de quien llama.
     */
    Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after);

    /**
     * Comprueba que se puede programar dinero con esa cuenta y esa categoría: existen en el espacio, no están archivadas
     * (400 VALIDATION_ERROR) y la categoría es del tipo indicado (422 CATEGORY_KIND_MISMATCH).
     *
     * @param currentCategoryId la que ya tenía lo que se edita (null al crear): se acepta aunque esté archivada
     */
    Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId);

    /**
     * Una cuenta del espacio (también archivada), o vacío si no existe. Dentro de una transacción nadie puede borrarla ni
     * cambiarla hasta que termine: lo que se guarde sobre ella debe ir en la misma. Vale también para {@link #checkReferences}.
     */
    Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId);

    /** Unidades de {@code to} por 1 de {@code from}: el último tipo de cambio guardado hasta ese día, o vacío si no hay. */
    Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date);

    /** La categoría de egresos con uno de esos nombres (aunque esté archivada); si no existe, la crea en el idioma de la petición. */
    Mono<UUID> expenseCategoryNamed(WorkspaceAccess access, String spanish, String english);

    /** Borra (lógicamente) el movimiento registrado con esa clave de idempotencia; si no existe o ya se borró, nada. */
    Mono<Void> deleteByIdempotencyKey(WorkspaceAccess access, String idempotencyKey);

    /** Borra (lógicamente) un movimiento que creó el módulo que llama; si ya se borró, nada. No avisa a los demás módulos. */
    Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId);

    /**
     * Un movimiento del espacio, o vacío si no existe o se borró. Dentro de una transacción nadie puede borrarlo ni cambiarlo
     * hasta que termine.
     */
    Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId);

    /** El movimiento registrado con esa clave, borrado o no; vacío si no hay ninguno o la clave viene vacía. */
    Mono<RegisteredTransaction> findByIdempotencyKey(WorkspaceAccess access, String idempotencyKey);

    /** Los egresos programados de un proyecto, del más próximo al más lejano. */
    Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId);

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
