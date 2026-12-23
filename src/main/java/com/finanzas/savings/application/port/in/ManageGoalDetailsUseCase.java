package com.finanzas.savings.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Lugares y rubros de una meta. */
public interface ManageGoalDetailsUseCase {

    Flux<GoalPlace> places(WorkspaceAccess access, UUID goalId);

    Mono<GoalPlace> createPlace(WorkspaceAccess access, UUID goalId, PlaceCommand command);

    Mono<GoalPlace> updatePlace(WorkspaceAccess access, UUID goalId, UUID placeId, PlaceCommand command);

    Mono<Void> deletePlace(WorkspaceAccess access, UUID goalId, UUID placeId);

    Flux<GoalItem> items(WorkspaceAccess access, UUID goalId);

    Mono<GoalItem> createItem(WorkspaceAccess access, UUID goalId, GoalItemCommand command);

    Mono<GoalItem> updateItem(WorkspaceAccess access, UUID goalId, UUID itemId, GoalItemCommand command);

    Mono<Void> deleteItem(WorkspaceAccess access, UUID goalId, UUID itemId);
}
