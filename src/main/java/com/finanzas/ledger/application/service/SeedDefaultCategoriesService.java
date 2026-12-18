package com.finanzas.ledger.application.service;

import com.finanzas.ledger.application.port.in.SeedDefaultCategoriesUseCase;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.DefaultCategories;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class SeedDefaultCategoriesService implements SeedDefaultCategoriesUseCase {

    private static final Logger log = LoggerFactory.getLogger(SeedDefaultCategoriesService.class);

    private final CategoryRepository categories;
    private final TransactionRunner tx;
    private final Clock clock;

    SeedDefaultCategoriesService(CategoryRepository categories, TransactionRunner tx, Clock clock) {
        this.categories = categories;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Solo siembra si el espacio nunca tuvo categorías (las borradas cuentan): así no reaparece lo que la persona
     * eliminó. Si dos procesos siembran a la vez, el índice único ignora lo repetido.
     */
    @Override
    public Mono<Boolean> seedFor(WorkspaceId workspaceId) {
        return categories.hasAny(workspaceId).flatMap(has -> has
                ? Mono.just(false)
                : tx.inTransaction(categories.saveDefaults(workspaceId, DefaultCategories.forWorkspace(workspaceId),
                        clock.instant())).thenReturn(true)
                .doOnSuccess(created -> log.info("Categorías iniciales creadas workspace={}", workspaceId.value())));
    }

    @Override
    public Mono<Integer> seedAllMissing() {
        return categories.findWorkspacesWithoutCategories()
                .concatMap(this::seedFor)
                .filter(created -> created)
                .collectList()
                .map(List::size);
    }
}
