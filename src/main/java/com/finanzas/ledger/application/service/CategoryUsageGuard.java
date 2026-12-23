package com.finanzas.ledger.application.service;

import com.finanzas.ledger.api.CategoryUsageContributor;
import com.finanzas.ledger.application.port.out.CategoryUsagePort;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** ¿Una categoría está en uso? Lo está si tiene movimientos o si algún {@link CategoryUsageContributor} la necesita. */
@Component
class CategoryUsageGuard {

    private final CategoryUsagePort usage;
    private final ObjectProvider<CategoryUsageContributor> contributors;
    private final List<CategoryUsageContributor> fixed;

    @Autowired
    CategoryUsageGuard(CategoryUsagePort usage, ObjectProvider<CategoryUsageContributor> contributors) {
        this.usage = usage;
        this.contributors = contributors;
        this.fixed = null;
    }

    /** Para pruebas: una lista fija en lugar del contenedor de Spring. */
    CategoryUsageGuard(CategoryUsagePort usage, List<CategoryUsageContributor> fixed) {
        this.usage = usage;
        this.contributors = null;
        this.fixed = fixed;
    }

    Mono<Boolean> isInUse(WorkspaceId workspaceId, UUID categoryId) {
        return usage.hasTransactionsInCategory(workspaceId, categoryId).flatMap(has -> {
            if (has) {
                return Mono.just(true);
            }
            List<CategoryUsageContributor> all = fixed != null ? fixed : contributors.orderedStream().toList();
            return Flux.fromIterable(all)
                    .concatMap(contributor -> contributor.isCategoryInUse(workspaceId, categoryId))
                    .filter(inUse -> inUse)
                    .hasElements();
        });
    }
}
