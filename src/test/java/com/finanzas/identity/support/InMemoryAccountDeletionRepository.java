package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Guarda lo último que se programó. Borrar de verdad se prueba con PostgreSQL en AccountDeletionTest. */
public class InMemoryAccountDeletionRepository implements AccountDeletionRepository {

    public Instant at;
    public final Map<UserId, Instant> postponed = new HashMap<>();
    public List<UserId> due = List.of();
    public final List<UserId> erased = new ArrayList<>();
    public List<SpaceDecision> decisions = new ArrayList<>();
    public List<PromisedSpace> promises = List.of();
    public List<UserId> toRemind = List.of();
    public final List<UserId> reminded = new ArrayList<>();

    @Override
    public Mono<Void> schedule(UserId userId, Instant when, List<SpaceDecision> chosen) {
        return Mono.fromRunnable(() -> {
            at = when;
            decisions = chosen;
        });
    }

    @Override
    public Mono<Void> cancel(UserId userId) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> postpone(UserId userId, Instant when) {
        return Mono.fromRunnable(() -> postponed.put(userId, when));
    }

    @Override
    public Flux<SpaceDecision> decisions(UserId userId) {
        return Flux.fromIterable(decisions);
    }

    @Override
    public Flux<PromisedSpace> promisedTo(UserId heir) {
        return Flux.fromIterable(promises);
    }

    @Override
    public Flux<PromisedSpace> promisedTo(EmailAddress invited) {
        return Flux.empty();
    }

    @Override
    public Mono<Long> giveTimeToRemind(Instant now, Instant at) {
        return Mono.just(0L);   // se prueba con PostgreSQL
    }

    @Override
    public Flux<UserId> findToRemind(Instant now, Instant until) {
        return Flux.fromIterable(toRemind).filter(id -> !reminded.contains(id));
    }

    @Override
    public Mono<Void> markReminded(UserId userId, Instant when) {
        return Mono.fromRunnable(() -> reminded.add(userId));
    }

    @Override
    public Flux<PromisedSpace> promisedBy(UUID invitationId) {
        return Flux.fromIterable(promises);
    }

    @Override
    public Mono<Void> heirAccepted(UUID invitationId, UserId heir) {
        return Mono.fromRunnable(() -> decisions = decisions.stream()
                .map(d -> invitationId.equals(d.invitationId()) ? new SpaceDecision(d.workspaceId(), heir) : d).toList());
    }

    @Override
    public Flux<UserId> findDue(Instant now) {
        return Flux.fromIterable(due);
    }

    @Override
    public Mono<Void> deleteWorkspace(WorkspaceId workspaceId) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> scheduleWorkspace(WorkspaceId workspaceId, Instant when) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> cancelWorkspace(WorkspaceId workspaceId) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> forgetWorkspace(WorkspaceId workspaceId) {
        return Mono.empty();
    }

    @Override
    public Flux<WorkspaceId> findDueWorkspaces(Instant now) {
        return Flux.empty();
    }

    @Override
    public Mono<Boolean> deleteWorkspaceIfDue(WorkspaceId workspaceId, Instant now) {
        return Mono.just(false);
    }

    @Override
    public Mono<Void> erase(User before, User after, Instant now) {
        return Mono.fromRunnable(() -> erased.add(before.id()));
    }
}
