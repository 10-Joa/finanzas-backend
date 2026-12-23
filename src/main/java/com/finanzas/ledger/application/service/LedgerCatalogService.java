package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.api.CategoryInfo;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class LedgerCatalogService implements LedgerCatalog {

    private final AccountRepository accounts;
    private final CategoryRepository categories;

    LedgerCatalogService(AccountRepository accounts, CategoryRepository categories) {
        this.accounts = accounts;
        this.categories = categories;
    }

    @Override
    public Flux<AccountName> accounts(WorkspaceAccess access) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return accounts.findAll(access.workspaceId(), true)
                    .map(a -> new AccountName(a.id(), a.name(), a.currency(), a.archived()));
        });
    }

    @Override
    public Flux<CategoryInfo> categories(WorkspaceAccess access) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return categories.findAll(access.workspaceId(), null).map(LedgerCatalogService::toInfo);
        });
    }

    @Override
    public Mono<CategoryInfo> findCategory(WorkspaceAccess access, UUID categoryId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return categories.findById(access.workspaceId(), categoryId).map(LedgerCatalogService::toInfo);
        });
    }

    private static CategoryInfo toInfo(Category c) {
        return new CategoryInfo(c.id(), c.parentId(), c.name(), c.kind().name(), c.archived());
    }
}
