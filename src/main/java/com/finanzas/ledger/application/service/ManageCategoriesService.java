package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.CategoryCommand;
import com.finanzas.ledger.application.port.in.ManageCategoriesUseCase;
import com.finanzas.ledger.application.port.out.CategoryRepository;
import com.finanzas.ledger.domain.Category;
import com.finanzas.ledger.domain.CategoryKind;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ManageCategoriesService implements ManageCategoriesUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageCategoriesService.class);

    private final CategoryRepository categories;
    private final CategoryUsageGuard usage;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ManageCategoriesService(CategoryRepository categories, CategoryUsageGuard usage, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.categories = categories;
        this.usage = usage;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<Category> create(WorkspaceAccess access, CategoryCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            CategoryKind kind = CategoryKind.parse(command.kind(), "kind");
            return tx.inTransaction(loadParent(workspaceId, command.parentId()).flatMap(parent -> {
                        Category category = Category.create(workspaceId, command.name(), kind, parent.orElse(null));
                        return categories.existsByName(workspaceId, kind, category.name(), category.parentId(), null)
                                .flatMap(taken -> taken ? Mono.<Category>error(nameTaken()) : categories.save(category))
                                .flatMap(saved -> changes.created(access, "category", saved.id(), saved).thenReturn(saved));
                    }))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(created -> log.info("Categoría creada user={} workspace={} categoría={} tipo={}",
                            access.userId().value(), workspaceId.value(), created.id(), kind));
        });
    }

    @Override
    public Mono<Category> update(WorkspaceAccess access, UUID categoryId, CategoryCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            CategoryKind kind = CategoryKind.parse(command.kind(), "kind");
            return tx.inTransaction(categories.findById(workspaceId, categoryId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La categoría")))
                            .flatMap(current -> loadParent(workspaceId, command.parentId()).flatMap(parent -> {
                                Category updated = current.withChanges(command.name(), kind, parent.orElse(null));
                                return categories.findChildren(workspaceId, categoryId).hasElements()
                                        .flatMap(hasChildren -> {
                                            if (hasChildren && updated.parentId() != null) {
                                                return Mono.<Category>error(new ValidationException("parentId",
                                                        "Una categoría con subcategorías no puede ser a la vez subcategoría"));
                                            }
                                            Mono<Boolean> kindChangeBlocked = current.kind() == updated.kind()
                                                    ? Mono.just(false)
                                                    : hasChildren ? Mono.just(true) : usage.isInUse(workspaceId, categoryId);
                                            return kindChangeBlocked.flatMap(blocked -> blocked
                                                    ? Mono.<Category>error(new BusinessRuleException("CATEGORY_KIND_MISMATCH",
                                                    "No se puede cambiar el tipo de una categoría con movimientos, subcategorías o reglas recurrentes"))
                                                    : categories.existsByName(workspaceId, updated.kind(), updated.name(),
                                                    updated.parentId(), categoryId)
                                                    .flatMap(taken -> taken
                                                            ? Mono.<Category>error(nameTaken())
                                                            : categories.update(updated)
                                                            .flatMap(saved -> changes.updated(access, "category", categoryId, current, saved)
                                                                    .thenReturn(saved))));
                                        });
                            })))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(updated -> log.info("Categoría actualizada user={} workspace={} categoría={}",
                            access.userId().value(), workspaceId.value(), categoryId));
        });
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID categoryId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            return tx.inTransaction(categories.findById(workspaceId, categoryId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La categoría")))
                            .flatMap(root -> categories.findChildren(workspaceId, categoryId).collectList().flatMap(children -> {
                                List<Category> all = new ArrayList<>(children);
                                all.add(root);
                                Mono<Void> chain = Mono.empty();
                                for (Category category : all) {
                                    chain = chain.then(removeOrArchive(access, category));
                                }
                                return chain;
                            })))
                    .doOnSuccess(done -> log.info("Categoría borrada o archivada user={} workspace={} categoría={}",
                            access.userId().value(), workspaceId.value(), categoryId));
        });
    }

    @Override
    public Mono<Category> restore(WorkspaceAccess access, UUID categoryId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId workspaceId = access.workspaceId();
            return tx.inTransaction(categories.findById(workspaceId, categoryId)
                            .switchIfEmpty(Mono.error(() -> new NotFoundException("La categoría")))
                            .flatMap(category -> !category.archived() ? Mono.just(category)
                                    : category.parentId() == null ? activate(access, category, category.reactivate())
                                    : categories.findById(workspaceId, category.parentId())
                                            .flatMap(parent -> (parent.archived()
                                                    ? activate(access, parent, parent.reactivate()) : Mono.just(parent))
                                                    .then(Mono.defer(() -> activate(access, category, category.reactivate()))))
                                            .switchIfEmpty(Mono.defer(() -> toFirstLevel(access, category)))))
                    .onErrorMap(DuplicateKeyException.class, e -> nameTaken())
                    .doOnSuccess(done -> log.info("Categoría reactivada user={} workspace={} categoría={}",
                            access.userId().value(), workspaceId.value(), categoryId));
        });
    }

    private Mono<Category> toFirstLevel(WorkspaceAccess access, Category category) {
        Category orphan = category.reactivate().withChanges(category.name(), category.kind(), null);
        return categories.existsByName(access.workspaceId(), orphan.kind(), orphan.name(), null, orphan.id())
                .flatMap(taken -> taken ? Mono.<Category>error(nameTaken()) : activate(access, category, orphan));
    }

    private Mono<Category> activate(WorkspaceAccess access, Category before, Category after) {
        return categories.update(after)
                .flatMap(saved -> changes.updated(access, "category", before.id(), before, saved).thenReturn(saved));
    }

    /** En uso (movimientos o reglas recurrentes) se archiva: sigue en el historial. Sin uso se borra. */
    private Mono<Void> removeOrArchive(WorkspaceAccess access, Category category) {
        WorkspaceId workspaceId = access.workspaceId();
        return usage.isInUse(workspaceId, category.id()).flatMap(has -> has
                ? categories.update(category.archive())
                        .flatMap(archived -> changes.updated(access, "category", category.id(), category, archived))
                : categories.markDeleted(workspaceId, category.id(), clock.instant())
                        .then(Mono.defer(() -> changes.deleted(access, "category", category.id(), category))));
    }

    private Mono<Optional<Category>> loadParent(WorkspaceId workspaceId, UUID parentId) {
        if (parentId == null) {
            return Mono.just(Optional.<Category>empty());
        }
        return categories.findById(workspaceId, parentId)
                .switchIfEmpty(Mono.error(() -> new ValidationException("parentId", "La categoría padre no existe")))
                .map(Optional::of);
    }

    private static BusinessRuleException nameTaken() {
        return new BusinessRuleException("CATEGORY_NAME_TAKEN", "Ya existe una categoría con ese nombre");
    }
}
