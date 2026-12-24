package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.AccountTypeRepository;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryAccountTypeRepository implements AccountTypeRepository {

    private final Map<UUID, CustomAccountType> saved = new LinkedHashMap<>();
    private final InMemoryAccountRepository accounts;

    public InMemoryAccountTypeRepository(InMemoryAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public Mono<CustomAccountType> save(CustomAccountType type) {
        saved.put(type.id(), type);
        return Mono.just(type);
    }

    @Override
    public Mono<CustomAccountType> update(CustomAccountType type) {
        return save(type);
    }

    @Override
    public Flux<CustomAccountType> findAll(WorkspaceId workspaceId) {
        return Flux.fromStream(saved.values().stream().filter(t -> t.workspaceId().equals(workspaceId))
                .sorted(Comparator.comparing(t -> t.name().toLowerCase())));
    }

    @Override
    public Mono<CustomAccountType> findByIdForShare(WorkspaceId workspaceId, UUID id) {
        return findAll(workspaceId).filter(t -> t.id().equals(id)).next();
    }

    @Override
    public Mono<CustomAccountType> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findByIdForShare(workspaceId, id);
    }

    @Override
    public Mono<Boolean> existsLike(CustomAccountType type) {
        return findAll(type.workspaceId()).any(t -> t.name().equalsIgnoreCase(type.name()) && !t.id().equals(type.id()));
    }

    @Override
    public Mono<Boolean> isInUse(WorkspaceId workspaceId, UUID id) {
        return accounts.findAll(workspaceId, true).any(a -> id.equals(a.customTypeId()));
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        saved.remove(id);
        return Mono.empty();
    }
}
