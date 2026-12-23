package com.finanzas.savings.application.port.out;

import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.GoalStatus;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Metas, lugares y rubros. Lo borrado no se devuelve nunca. */
public interface GoalRepository {

    Mono<SavingsGoal> save(SavingsGoal goal);

    Mono<SavingsGoal> update(SavingsGoal goal);

    Flux<SavingsGoal> findAll(WorkspaceId workspaceId, GoalStatus status);

    Mono<SavingsGoal> findById(WorkspaceId workspaceId, UUID id);

    /** Bloquea la meta hasta el final de la transacción y la lee después, con sus sumas al día. */
    Mono<SavingsGoal> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    /** ¿La usa como cuenta de ahorro una meta en IDEA, ACTIVE o PAUSED? */
    Mono<Boolean> existsOpenWithAccount(WorkspaceId workspaceId, UUID accountId);

    Flux<GoalPlace> findPlaces(WorkspaceId workspaceId, UUID goalId);

    Mono<GoalPlace> savePlace(WorkspaceId workspaceId, GoalPlace place);

    Mono<GoalPlace> updatePlace(WorkspaceId workspaceId, GoalPlace place);

    Mono<Void> markPlaceDeleted(WorkspaceId workspaceId, UUID placeId, Instant at);

    Flux<GoalItem> findItems(WorkspaceId workspaceId, UUID goalId);

    Mono<GoalItem> saveItem(WorkspaceId workspaceId, GoalItem item);

    Mono<GoalItem> updateItem(WorkspaceId workspaceId, GoalItem item);

    Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at);
}
