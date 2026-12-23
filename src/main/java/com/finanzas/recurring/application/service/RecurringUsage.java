package com.finanzas.recurring.application.service;

import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.ledger.api.CategoryUsageContributor;
import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Le dice a ledger qué cuentas y categorías usan las reglas: la cuenta no se puede borrar; la categoría se archiva. */
@Component
class RecurringUsage implements AccountUsageContributor, CategoryUsageContributor {

    private final RecurringRuleRepository rules;

    RecurringUsage(RecurringRuleRepository rules) {
        this.rules = rules;
    }

    @Override
    public Mono<Boolean> isAccountInUse(WorkspaceId workspaceId, UUID accountId) {
        return rules.existsRunningWithAccount(workspaceId, accountId);
    }

    @Override
    public Mono<Boolean> isCategoryInUse(WorkspaceId workspaceId, UUID categoryId) {
        return rules.existsWithCategory(workspaceId, categoryId);
    }
}
