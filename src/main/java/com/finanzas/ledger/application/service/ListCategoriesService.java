package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ListCategoriesQuery;
import com.finanzas.ledger.application.port.in.SeedDefaultCategoriesUseCase;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import java.util.List;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ListCategoriesService implements ListCategoriesQuery {

    private final CategoryRepository categories;
    private final SeedDefaultCategoriesUseCase seed;

    ListCategoriesService(CategoryRepository categories, SeedDefaultCategoriesUseCase seed) {
        this.categories = categories;
        this.seed = seed;
    }

    /**
     * Red de seguridad: si no hay ninguna, se intenta sembrar las iniciales (idempotente) por si el evento de creación
     * del espacio aún no terminó o el espacio es anterior a este módulo. Así la lista no sale vacía por una carrera.
     */
    @Override
    public Flux<Category> list(WorkspaceAccess access, String kind) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            CategoryKind parsed = CategoryKind.parseOptional(kind, "kind");
            return categories.findAll(access.workspaceId(), parsed).collectList().flatMap(found -> found.isEmpty()
                    ? seed.seedFor(access.workspaceId())
                    .then(Mono.defer(() -> categories.findAll(access.workspaceId(), parsed).collectList()))
                    : Mono.<List<Category>>just(found));
        }).flatMapMany(Flux::fromIterable);
    }
}
