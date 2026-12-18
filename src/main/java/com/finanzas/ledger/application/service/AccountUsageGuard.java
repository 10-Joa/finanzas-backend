package com.finanzas.ledger.application.service;

import com.finanzas.ledger.api.AccountUsageContributor;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Pregunta a todos los módulos que implementen {@link AccountUsageContributor} si una cuenta les sirve. Hoy no hay
 * ninguno (responde que no está en uso); recurring, installments y savings se suman en sus pasos sin tocar ledger.
 */
@Component
class AccountUsageGuard {

    private final ObjectProvider<AccountUsageContributor> contributors;
    private final List<AccountUsageContributor> fixed;

    @Autowired
    AccountUsageGuard(ObjectProvider<AccountUsageContributor> contributors) {
        this.contributors = contributors;
        this.fixed = null;
    }

    /** Para pruebas: una lista fija en lugar del contenedor de Spring. */
    AccountUsageGuard(List<AccountUsageContributor> fixed) {
        this.contributors = null;
        this.fixed = fixed;
    }

    Mono<Boolean> isInUse(WorkspaceId workspaceId, UUID accountId) {
        return Mono.defer(() -> {
            List<AccountUsageContributor> all = fixed != null ? fixed : contributors.orderedStream().toList();
            return Flux.fromIterable(all)
                    .concatMap(contributor -> contributor.isAccountInUse(workspaceId, accountId))
                    .filter(inUse -> inUse)
                    .hasElements();
        });
    }
}
