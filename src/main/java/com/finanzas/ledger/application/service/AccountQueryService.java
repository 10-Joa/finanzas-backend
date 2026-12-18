package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ListAccountsQuery;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.shared.domain.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class AccountQueryService implements ListAccountsQuery {

    private final AccountRepository accounts;

    AccountQueryService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public Flux<Account> list(WorkspaceAccess access, boolean includeArchived) {
        return Mono.defer(() -> Mono.just(RoleGuard.require(access, WorkspaceRole.VIEWER)))
                .flatMapMany(allowed -> accounts.findAll(access.workspaceId(), includeArchived));
    }

    @Override
    public Mono<Account> get(WorkspaceAccess access, UUID accountId) {
        return Mono.defer(() -> Mono.just(RoleGuard.require(access, WorkspaceRole.VIEWER)))
                .flatMap(allowed -> accounts.findById(access.workspaceId(), accountId))
                .switchIfEmpty(Mono.error(() -> new NotFoundException("La cuenta")));
    }
}
