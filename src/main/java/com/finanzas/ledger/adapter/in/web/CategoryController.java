package com.finanzas.ledger.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.adapter.in.web.dto.CategoryRequest;
import com.finanzas.ledger.adapter.in.web.dto.CategoryResponse;
import com.finanzas.ledger.adapter.in.web.mapper.LedgerWebMapper;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.ListCategoriesQuery;
import com.finanzas.ledger.application.port.in.ManageCategoriesUseCase;
import com.finanzas.shared.web.CurrentWorkspace;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de categorías. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/categories")
class CategoryController {

    private final ManageCategoriesUseCase manage;
    private final ListCategoriesQuery query;

    CategoryController(ManageCategoriesUseCase manage, ListCategoriesQuery query) {
        this.manage = manage;
        this.query = query;
    }

    @GetMapping
    Flux<CategoryResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String kind) {
        return query.list(access, kind).map(LedgerWebMapper::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<CategoryResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody CategoryRequest body) {
        return manage.create(access, new CategoryCommand(body.name(), body.kind(), body.parentId()))
                .map(LedgerWebMapper::toResponse);
    }

    @PutMapping("/{categoryId}")
    Mono<CategoryResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID categoryId,
                                  @Valid @RequestBody CategoryRequest body) {
        return manage.update(access, categoryId, new CategoryCommand(body.name(), body.kind(), body.parentId()))
                .map(LedgerWebMapper::toResponse);
    }

    @DeleteMapping("/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID categoryId) {
        return manage.delete(access, categoryId);
    }

    @PostMapping("/{categoryId}/restore")
    Mono<CategoryResponse> restore(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID categoryId) {
        return manage.restore(access, categoryId).map(LedgerWebMapper::toResponse);
    }
}
