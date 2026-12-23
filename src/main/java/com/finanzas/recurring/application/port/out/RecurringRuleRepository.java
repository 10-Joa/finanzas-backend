package com.finanzas.recurring.application.port.out;

import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Puerto de salida: reglas recurrentes. Las borradas no se ven en ninguna consulta. */
public interface RecurringRuleRepository {

    Mono<RecurringRule> save(RecurringRule rule);

    Mono<RecurringRule> update(RecurringRule rule);

    Mono<RecurringRule> findById(WorkspaceId workspaceId, UUID id);

    /** Como {@link #findById}, y hasta terminar la transacción nadie más puede cambiarla: dos ediciones a la vez van en fila. */
    Mono<RecurringRule> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    /** En orden de creación. */
    Flux<RecurringRule> findAll(WorkspaceId workspaceId);

    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    /** De TODOS los espacios: las activas que tienen algo por generar hasta {@code limit}, de la más atrasada a la más reciente. */
    Flux<RecurringRule> findDue(LocalDate limit);

    /** Guarda el avance solo si nadie lo movió entre tanto (otra instancia o una edición): responde si lo guardó. */
    Mono<Boolean> advance(RecurringRule from, LocalDate newPending);

    /** ¿Alguna regla que aún genera movimientos usa la cuenta? */
    Mono<Boolean> existsRunningWithAccount(WorkspaceId workspaceId, UUID accountId);

    /** ¿Alguna regla, aunque esté en pausa, usa la categoría? */
    Mono<Boolean> existsWithCategory(WorkspaceId workspaceId, UUID categoryId);
}
