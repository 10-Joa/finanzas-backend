package com.finanzas.savings.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.savings.application.port.in.GoalItemCommand;
import com.finanzas.savings.application.port.in.ManageGoalDetailsUseCase;
import com.finanzas.savings.application.port.in.PlaceCommand;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Lugares y rubros. Cada cambio bloquea la meta: así no se agrega nada a una que se está borrando. */
@Service
class GoalDetailsService implements ManageGoalDetailsUseCase {

    private final GoalRepository goals;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    GoalDetailsService(GoalRepository goals, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.goals = goals;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<GoalPlace> places(WorkspaceAccess access, UUID goalId) {
        return viewing(access, goalId).flatMapMany(goal -> goals.findPlaces(access.workspaceId(), goalId));
    }

    @Override
    public Mono<GoalPlace> createPlace(WorkspaceAccess access, UUID goalId, PlaceCommand c) {
        return editing(access, goalId, goal -> goals.savePlace(access.workspaceId(),
                GoalPlace.create(goal, c.name(), c.note(), c.estimatedCost(), c.visited(), c.sortOrder()))
                .flatMap(saved -> changes.created(access, "goal_place", saved.id(), saved).thenReturn(saved)));
    }

    @Override
    public Mono<GoalPlace> updatePlace(WorkspaceAccess access, UUID goalId, UUID placeId, PlaceCommand c) {
        return editing(access, goalId, goal -> place(access, goalId, placeId).flatMap(place -> goals.updatePlace(
                access.workspaceId(), place.revise(goal, c.name(), c.note(), c.estimatedCost(), c.visited(), c.sortOrder()))
                .flatMap(saved -> changes.updated(access, "goal_place", placeId, place, saved).thenReturn(saved))));
    }

    @Override
    public Mono<Void> deletePlace(WorkspaceAccess access, UUID goalId, UUID placeId) {
        return editing(access, goalId, goal -> place(access, goalId, placeId)
                .flatMap(place -> goals.markPlaceDeleted(access.workspaceId(), placeId, clock.instant())
                        .then(Mono.defer(() -> changes.deleted(access, "goal_place", placeId, place)))));
    }

    @Override
    public Flux<GoalItem> items(WorkspaceAccess access, UUID goalId) {
        return viewing(access, goalId).flatMapMany(goal -> goals.findItems(access.workspaceId(), goalId));
    }

    @Override
    public Mono<GoalItem> createItem(WorkspaceAccess access, UUID goalId, GoalItemCommand c) {
        return editing(access, goalId, goal -> goals.saveItem(access.workspaceId(),
                GoalItem.create(goal, c.name(), c.amount(), c.sortOrder()))
                .flatMap(saved -> changes.created(access, "goal_item", saved.id(), saved).thenReturn(saved)));
    }

    @Override
    public Mono<GoalItem> updateItem(WorkspaceAccess access, UUID goalId, UUID itemId, GoalItemCommand c) {
        return editing(access, goalId, goal -> item(access, goalId, itemId).flatMap(item -> goals.updateItem(
                access.workspaceId(), item.revise(goal, c.name(), c.amount(), c.sortOrder()))
                .flatMap(saved -> changes.updated(access, "goal_item", itemId, item, saved).thenReturn(saved))));
    }

    @Override
    public Mono<Void> deleteItem(WorkspaceAccess access, UUID goalId, UUID itemId) {
        return editing(access, goalId, goal -> item(access, goalId, itemId)
                .flatMap(item -> goals.markItemDeleted(access.workspaceId(), itemId, clock.instant())
                        .then(Mono.defer(() -> changes.deleted(access, "goal_item", itemId, item)))));
    }

    private Mono<SavingsGoal> viewing(WorkspaceAccess access, UUID goalId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return goals.findById(access.workspaceId(), goalId).switchIfEmpty(Mono.error(() -> new NotFoundException("La meta")));
        });
    }

    private <T> Mono<T> editing(WorkspaceAccess access, UUID goalId, Function<SavingsGoal, Mono<T>> action) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(goals.findByIdForUpdate(access.workspaceId(), goalId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("La meta")))
                    .flatMap(action));
        });
    }

    private Mono<GoalPlace> place(WorkspaceAccess access, UUID goalId, UUID placeId) {
        return goals.findPlaces(access.workspaceId(), goalId).filter(p -> p.id().equals(placeId)).next()
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El lugar")));
    }

    private Mono<GoalItem> item(WorkspaceAccess access, UUID goalId, UUID itemId) {
        return goals.findItems(access.workspaceId(), goalId).filter(i -> i.id().equals(itemId)).next()
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El rubro")));
    }
}
