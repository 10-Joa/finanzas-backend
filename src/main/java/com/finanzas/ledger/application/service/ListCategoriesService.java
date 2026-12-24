package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.ListCategoriesQuery;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
class ListCategoriesService implements ListCategoriesQuery {

    private final CategoryRepository categories;

    ListCategoriesService(CategoryRepository categories) {
        this.categories = categories;
    }

    @Override
    public Flux<Category> list(WorkspaceAccess access, String kind) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return categories.findAll(access.workspaceId(), CategoryKind.parseOptional(kind, "kind"));
        });
    }
}
