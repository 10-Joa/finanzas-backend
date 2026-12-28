package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.AccountName;
import com.finanzas.ledger.api.CategoryInfo;
import com.finanzas.ledger.api.LedgerCatalog;
import com.finanzas.ledger.application.port.out.AccountRepository;
import com.finanzas.ledger.application.port.out.AccountTypeRepository;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Account;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CustomAccountType;
import com.finanzas.shared.domain.Language;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class LedgerCatalogService implements LedgerCatalog {

    private final AccountRepository accounts;
    private final AccountTypeRepository types;
    private final CategoryRepository categories;

    LedgerCatalogService(AccountRepository accounts, AccountTypeRepository types, CategoryRepository categories) {
        this.accounts = accounts;
        this.types = types;
        this.categories = categories;
    }

    @Override
    public Flux<AccountName> accounts(WorkspaceAccess access) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return Mono.zip(accounts.findAll(access.workspaceId(), true).collectList(),
                            types.findAll(access.workspaceId()).collectMap(CustomAccountType::id, CustomAccountType::name))
                    .flatMapIterable(found -> named(found.getT1(), found.getT2()));
        });
    }

    private static List<AccountName> named(List<Account> all, Map<UUID, String> typeNames) {
        Map<String, Long> count = all.stream().collect(Collectors.groupingBy(a -> Account.nameKey(a.name()), Collectors.counting()));
        return all.stream().map(a -> {
            boolean alone = count.get(Account.nameKey(a.name())) == 1;
            return new AccountName(a.id(), a.name(), alone ? a.name() : label(a, typeNames, Language.SPANISH),
                    alone ? a.name() : label(a, typeNames, Language.ENGLISH), a.currency(), a.archived());
        }).toList();
    }

    private static String label(Account a, Map<UUID, String> typeNames, Language language) {
        String type = a.customTypeId() == null ? a.type().label(language) : typeNames.get(a.customTypeId());
        return a.name() + " (" + type + " " + a.currency().getCurrencyCode() + ")";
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
