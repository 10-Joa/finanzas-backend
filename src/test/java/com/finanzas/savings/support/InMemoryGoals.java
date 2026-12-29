package com.finanzas.savings.support;

import com.finanzas.savings.application.port.out.ContributionRepository;
import com.finanzas.savings.application.port.out.GoalRepository;
import com.finanzas.savings.domain.Contribution;
import com.finanzas.savings.domain.GoalItem;
import com.finanzas.savings.domain.GoalPlace;
import com.finanzas.savings.domain.GoalTotal;
import com.finanzas.savings.domain.GoalStatus;
import com.finanzas.savings.domain.SavingsGoal;
import com.finanzas.shared.domain.WorkspaceId;
import com.finanzas.savings.application.port.out.CoverAssetRepository;
import com.finanzas.savings.domain.CoverAsset;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Metas y aportes en memoria; las sumas se calculan al leer, como en la base de datos. */
public class InMemoryGoals implements GoalRepository, ContributionRepository, CoverAssetRepository {

    private final Map<UUID, SavingsGoal> goals = new LinkedHashMap<>();
    private final Map<UUID, GoalPlace> places = new LinkedHashMap<>();
    private final Map<UUID, GoalItem> items = new LinkedHashMap<>();
    private final Map<UUID, Contribution> contributions = new LinkedHashMap<>();
    private final Map<UUID, CoverAsset> covers = new LinkedHashMap<>();
    private final Map<UUID, UUID> coverOf = new LinkedHashMap<>();
    private final Map<UUID, Contribution> deleted = new LinkedHashMap<>();

    @Override
    public Mono<SavingsGoal> save(SavingsGoal goal) {
        return put(goals, goal.id(), goal);
    }

    @Override
    public Mono<SavingsGoal> update(SavingsGoal goal) {
        return put(goals, goal.id(), goal);
    }

    @Override
    public Flux<SavingsGoal> findAll(WorkspaceId workspaceId, GoalStatus status) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(goals.values()))).filter(g -> g.workspaceId().equals(workspaceId))
                .filter(g -> status == null || g.status() == status).map(this::withSums);
    }

    private SavingsGoal withSums(SavingsGoal g) {
        BigDecimal total = items.values().stream().filter(i -> i.goalId().equals(g.id())).map(GoalItem::amount).reduce(new BigDecimal("0.00"), BigDecimal::add);
        BigDecimal saved = contributions.values().stream().filter(c -> c.goalId().equals(g.id())).map(Contribution::amount).reduce(new BigDecimal("0.00"), BigDecimal::add);
        return new SavingsGoal(g.id(), g.workspaceId(), g.name(), g.status(), g.manualTarget(), g.currency(), g.targetDate(),
                g.datePrecision(), g.plannedMonthly(), g.expectedReturnRate(), g.linkedAccountId(), g.priority(), g.profile(),
                g.achievedAt(), total, saved, coverOf.get(g.id()));
    }

    @Override
    public Mono<SavingsGoal> findById(WorkspaceId workspaceId, UUID id) {
        return findAll(workspaceId, null).filter(g -> g.id().equals(id)).next();
    }

    @Override
    public Mono<SavingsGoal> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return Mono.fromRunnable(() -> goals.remove(id));
    }

    @Override
    public Mono<Boolean> existsOpenWithAccount(WorkspaceId workspaceId, UUID accountId) {
        return findAll(workspaceId, null).any(g -> accountId.equals(g.linkedAccountId()));
    }

    @Override
    public Flux<GoalPlace> findPlaces(WorkspaceId workspaceId, UUID goalId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(places.values()))).filter(p -> p.goalId().equals(goalId));
    }

    @Override
    public Mono<GoalPlace> savePlace(WorkspaceId workspaceId, GoalPlace place) {
        return put(places, place.id(), place);
    }

    @Override
    public Mono<GoalPlace> updatePlace(WorkspaceId workspaceId, GoalPlace place) {
        return put(places, place.id(), place);
    }

    @Override
    public Mono<Void> markPlaceDeleted(WorkspaceId workspaceId, UUID placeId, Instant at) {
        return Mono.fromRunnable(() -> places.remove(placeId));
    }

    @Override
    public Flux<GoalItem> findItems(WorkspaceId workspaceId, UUID goalId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(items.values()))).filter(i -> i.goalId().equals(goalId));
    }

    @Override
    public Mono<GoalItem> saveItem(WorkspaceId workspaceId, GoalItem item) {
        return put(items, item.id(), item);
    }

    @Override
    public Mono<GoalItem> updateItem(WorkspaceId workspaceId, GoalItem item) {
        return put(items, item.id(), item);
    }

    @Override
    public Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at) {
        return Mono.fromRunnable(() -> items.remove(itemId));
    }

    @Override
    public Mono<Contribution> save(WorkspaceId workspaceId, Contribution contribution) {
        return put(contributions, contribution.id(), contribution);
    }

    @Override
    public Mono<Void> update(WorkspaceId workspaceId, Contribution contribution) {
        return put(contributions, contribution.id(), contribution).then();
    }

    @Override
    public Flux<Contribution> findByGoal(WorkspaceId workspaceId, UUID goalId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(contributions.values()))).filter(c -> c.goalId().equals(goalId));
    }

    @Override
    public Mono<Contribution> findAnyById(WorkspaceId workspaceId, UUID id) {
        return Mono.fromSupplier(() -> contributions.getOrDefault(id, deleted.get(id)));
    }

    @Override
    public Mono<Contribution> findByTransaction(WorkspaceId workspaceId, UUID transactionId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(contributions.values())))
                .filter(c -> transactionId.equals(c.transactionId())).next();
    }

    /** También los borrados, como en la base de datos. */
    @Override
    public Mono<Boolean> existsForTransaction(WorkspaceId workspaceId, UUID transactionId) {
        return Mono.fromSupplier(() -> Stream.of(contributions, deleted).flatMap(m -> m.values().stream())
                .anyMatch(c -> transactionId.equals(c.transactionId())));
    }

    @Override
    public Mono<Void> markDeletedByTransaction(WorkspaceId workspaceId, UUID transactionId, Instant at) {
        return findByTransaction(workspaceId, transactionId).doOnNext(this::delete).then();
    }

    @Override
    public Mono<Void> markDeletedByGoal(WorkspaceId workspaceId, UUID goalId, Instant at) {
        return findByGoal(workspaceId, goalId).doOnNext(this::delete).then();
    }

    @Override
    public Mono<Void> markContributionDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return Mono.fromRunnable(() -> delete(contributions.get(id)));
    }

    @Override
    public Flux<GoalTotal> totals(WorkspaceId workspaceId, LocalDate from, LocalDate to) {
        return Flux.empty();   // se prueba con PostgreSQL
    }

    @Override
    public Mono<BigDecimal> sumSince(WorkspaceId workspaceId, UUID goalId, LocalDate from) {
        return findByGoal(workspaceId, goalId).filter(c -> !c.date().isBefore(from)).map(Contribution::amount)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
    }

    @Override
    public Mono<CoverAsset> findCover(WorkspaceId workspaceId, UUID goalId) {
        return Mono.fromSupplier(() -> covers.get(coverOf.get(goalId)));
    }

    @Override
    public Mono<Long> sizeOfOthers(SavingsGoal goal) {
        return Mono.fromSupplier(() -> covers.entrySet().stream().filter(e -> !e.getKey().equals(coverOf.get(goal.id())))
                .mapToLong(e -> e.getValue().content().length).sum());
    }

    @Override
    public Mono<Void> remove(SavingsGoal goal) {
        return Mono.fromRunnable(() -> {
            coverOf.remove(goal.id());
            covers.remove(goal.coverAssetId());
        });
    }

    @Override
    public Mono<Void> replace(SavingsGoal goal, CoverAsset cover) {
        return Mono.fromRunnable(() -> {
            covers.put(cover.id(), cover);
            coverOf.put(goal.id(), cover.id());
            covers.remove(goal.coverAssetId());
        });
    }

    private void delete(Contribution c) {
        deleted.put(c.id(), contributions.remove(c.id()));
    }

    private static <T> Mono<T> put(Map<UUID, T> map, UUID id, T value) {
        return Mono.fromSupplier(() -> {
            map.put(id, value);
            return value;
        });
    }
}
