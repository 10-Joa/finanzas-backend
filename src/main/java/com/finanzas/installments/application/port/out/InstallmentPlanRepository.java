package com.finanzas.installments.application.port.out;

import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Puerto de salida: planes con sus cuotas. Los borrados no se ven en ninguna consulta. */
public interface InstallmentPlanRepository {

    /** Guarda el plan y sus cuotas; debe llamarse dentro de una transacción. */
    Mono<InstallmentPlan> save(InstallmentPlan plan);

    Mono<InstallmentPlan> findById(WorkspaceId workspaceId, UUID id);

    /** Igual que {@link #findById}, pero bloquea el plan hasta que termine la transacción: dos pagos a la vez van en fila. */
    Mono<InstallmentPlan> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    /** Los que no están borrados, también los terminados. */
    Mono<Long> count(WorkspaceId workspaceId);

    /** En orden de creación. */
    Flux<InstallmentPlan> findAll(WorkspaceId workspaceId);

    /** Guarda cómo quedó esa cuota (pagada o pendiente otra vez) y el estado del plan. */
    Mono<Void> savePayment(InstallmentPlan plan, int number);

    /** Las cuotas pagadas con ese movimiento vuelven a pendientes y sus planes a activos. Responde cómo estaban. */
    Flux<Reopened> reopenPaidWith(WorkspaceId workspaceId, UUID transactionId);

    /** ¿Ese movimiento es el pago propio de una cuota, y no el de la tarjeta entera? */
    Mono<Boolean> isPaymentOfOne(WorkspaceId workspaceId, UUID transactionId);

    /** Se borró a mano el cargo de su interés: la cuota sigue pagada, pero ya no lo cita. */
    Mono<Void> forgetInterest(WorkspaceId workspaceId, UUID transactionId);

    /** {@code interestTransactionId}: el interés que se cargó a la tarjeta con esa cuota, o null. */
    record Reopened(UUID planId, UUID interestTransactionId) {
    }

    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    Mono<Boolean> existsActiveWithCard(WorkspaceId workspaceId, UUID accountId);

    /** Si ese movimiento es la compra de un plan, también terminado: si se deshace un pago, vuelve a estar activo. */
    Mono<Boolean> existsWithPurchase(WorkspaceId workspaceId, UUID transactionId);
}
