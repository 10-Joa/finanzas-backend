package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryAccountRepository implements AccountRepository {

    private final List<Account> saved = new ArrayList<>();
    private final Set<UUID> deleted = new HashSet<>();
    private boolean duplicateOnSave;

    public List<Account> all() {
        return saved;
    }

    /** Simula la carrera en la que el índice único de la base rechaza el insert. */
    public void failNextSaveWithDuplicate() {
        duplicateOnSave = true;
    }

    public boolean isDeleted(UUID id) {
        return deleted.contains(id);
    }

    @Override
    public Mono<Account> save(Account account) {
        if (duplicateOnSave) {
            duplicateOnSave = false;
            return Mono.error(new DuplicateKeyException("ux_accounts_name"));
        }
        saved.add(account);
        return Mono.just(account);
    }

    @Override
    public Mono<Account> update(Account account) {
        saved.replaceAll(a -> a.id().equals(account.id()) ? account : a);
        return Mono.just(account);
    }

    @Override
    public Mono<Account> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(saved.stream()
                .filter(a -> a.id().equals(id) && a.workspaceId().equals(workspaceId) && !deleted.contains(a.id()))
                .findFirst());
    }

    @Override
    public Mono<Account> findByIdForShare(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Mono<Account> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Mono<Account> findExtraOf(WorkspaceId workspaceId, UUID cardId) {
        return findAll(workspaceId, true).filter(a -> cardId.equals(a.mainCardId())).next();
    }

    @Override
    public Flux<Account> findAll(WorkspaceId workspaceId, boolean includeArchived) {
        return Flux.fromIterable(saved.stream()
                .filter(a -> a.workspaceId().equals(workspaceId) && !deleted.contains(a.id()) && (includeArchived || !a.archived()))
                .toList());
    }

    @Override
    public Mono<Boolean> existsLike(Account account) {
        return Mono.just(saved.stream().anyMatch(a -> a.workspaceId().equals(account.workspaceId()) && !deleted.contains(a.id())
                && a.looksLike(account) && !a.id().equals(account.id())));
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        deleted.add(id);
        return Mono.empty();
    }
}
