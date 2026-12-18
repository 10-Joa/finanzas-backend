package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryCategoryRepository implements CategoryRepository {

    private final List<Category> saved = new ArrayList<>();
    private final Set<UUID> deleted = new HashSet<>();
    private final List<WorkspaceId> knownWorkspaces = new ArrayList<>();

    public List<Category> all() {
        return saved;
    }

    /** Los espacios que existen (para probar el rellenado de los que no tienen categorías). */
    public void knowWorkspace(WorkspaceId workspaceId) {
        knownWorkspaces.add(workspaceId);
    }

    public boolean isDeleted(UUID id) {
        return deleted.contains(id);
    }

    private boolean live(Category c) {
        return !deleted.contains(c.id());
    }

    @Override
    public Mono<Category> save(Category category) {
        saved.add(category);
        return Mono.just(category);
    }

    @Override
    public Mono<Category> update(Category category) {
        saved.replaceAll(c -> c.id().equals(category.id()) ? category : c);
        return Mono.just(category);
    }

    @Override
    public Mono<Category> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(saved.stream()
                .filter(c -> c.id().equals(id) && c.workspaceId().equals(workspaceId) && live(c)).findFirst());
    }

    @Override
    public Flux<Category> findAll(WorkspaceId workspaceId, CategoryKind kind) {
        return Flux.fromIterable(saved.stream()
                .filter(c -> c.workspaceId().equals(workspaceId) && live(c) && (kind == null || c.kind() == kind)).toList());
    }

    @Override
    public Flux<Category> findChildren(WorkspaceId workspaceId, UUID parentId) {
        return Flux.fromIterable(saved.stream()
                .filter(c -> c.workspaceId().equals(workspaceId) && live(c) && parentId.equals(c.parentId())).toList());
    }

    @Override
    public Mono<Boolean> existsByName(WorkspaceId workspaceId, CategoryKind kind, String name, UUID parentId, UUID excludeId) {
        return Mono.just(saved.stream().anyMatch(c -> c.workspaceId().equals(workspaceId) && live(c) && c.kind() == kind
                && Category.nameKey(c.name()).equals(Category.nameKey(name)) && Objects.equals(c.parentId(), parentId)
                && !c.id().equals(excludeId)));
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        deleted.add(id);
        return Mono.empty();
    }

    @Override
    public Mono<Boolean> hasAny(WorkspaceId workspaceId) {
        return Mono.just(saved.stream().anyMatch(c -> c.workspaceId().equals(workspaceId)));
    }

    @Override
    public Mono<Void> saveDefaults(WorkspaceId workspaceId, List<Category> categories, Instant firstCreatedAt) {
        for (Category category : categories) {
            boolean clash = saved.stream().anyMatch(c -> c.workspaceId().equals(workspaceId) && live(c)
                    && c.kind() == category.kind() && Category.nameKey(c.name()).equals(Category.nameKey(category.name()))
                    && c.parentId() == null);
            if (!clash) {
                saved.add(category);
            }
        }
        return Mono.empty();
    }

    @Override
    public Flux<WorkspaceId> findWorkspacesWithoutCategories() {
        return Flux.fromIterable(knownWorkspaces.stream()
                .filter(ws -> saved.stream().noneMatch(c -> c.workspaceId().equals(ws))).toList());
    }
}
