package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.AccountUsagePort;
import com.finanzas.ledger.application.port.out.CategoryUsagePort;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Dice qué cuentas y categorías «tienen movimientos» sin necesitar el módulo de movimientos (paso 4). */
public class FakeLedgerUsage implements AccountUsagePort, CategoryUsagePort {

    private final Set<UUID> accounts = new HashSet<>();
    private final Set<UUID> categories = new HashSet<>();

    public void accountHasTransactions(UUID accountId) {
        accounts.add(accountId);
    }

    public void categoryHasTransactions(UUID categoryId) {
        categories.add(categoryId);
    }

    @Override
    public Mono<Boolean> hasTransactions(WorkspaceId workspaceId, UUID accountId) {
        return Mono.just(accounts.contains(accountId));
    }

    @Override
    public Mono<Boolean> hasTransactionsInCategory(WorkspaceId workspaceId, UUID categoryId) {
        return Mono.just(categories.contains(categoryId));
    }
}
