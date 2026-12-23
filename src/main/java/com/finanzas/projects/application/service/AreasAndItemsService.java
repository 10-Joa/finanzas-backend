package com.finanzas.projects.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.projects.application.port.in.AreaCommand;
import com.finanzas.projects.application.port.in.ItemCommand;
import com.finanzas.projects.application.port.in.ManageAreasAndItemsUseCase;
import com.finanzas.projects.application.port.out.ProjectPaymentsQueryPort;
import com.finanzas.projects.application.port.out.ProjectRepository;
import com.finanzas.projects.domain.ItemDraft;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** Áreas y trabajos. Cada cambio bloquea el proyecto: así nadie usa un área o un trabajo mientras se borra. */
@Service
class AreasAndItemsService implements ManageAreasAndItemsUseCase {

    private final ProjectRepository projects;
    private final ProjectPaymentsQueryPort payments;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    AreasAndItemsService(ProjectRepository projects, ProjectPaymentsQueryPort payments, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.projects = projects;
        this.payments = payments;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<ProjectArea> createArea(WorkspaceAccess access, UUID projectId, AreaCommand c) {
        return editing(access, projectId, project ->
                projects.saveArea(access.workspaceId(), ProjectArea.create(projectId, c.name(), c.sortOrder()))
                        .flatMap(saved -> changes.created(access, "project_area", saved.id(), saved).thenReturn(saved)));
    }

    @Override
    public Mono<ProjectArea> updateArea(WorkspaceAccess access, UUID projectId, UUID areaId, AreaCommand c) {
        return editing(access, projectId, project -> area(access.workspaceId(), projectId, areaId)
                .flatMap(area -> projects.updateArea(access.workspaceId(), area.revise(c.name(), c.sortOrder()))
                        .flatMap(saved -> changes.updated(access, "project_area", areaId, area, saved).thenReturn(saved))));
    }

    @Override
    public Mono<Void> deleteArea(WorkspaceAccess access, UUID projectId, UUID areaId) {
        WorkspaceId ws = access.workspaceId();
        return editing(access, projectId, project -> area(ws, projectId, areaId)
                .flatMap(area -> projects.findItems(ws, projectId).any(item -> areaId.equals(item.areaId())).flatMap(used -> used
                        ? Mono.<Void>error(new ConflictException("AREA_NOT_EMPTY", "El área tiene trabajos; muévelos o bórralos antes"))
                        : projects.markAreaDeleted(ws, areaId, clock.instant())
                                .then(Mono.defer(() -> changes.deleted(access, "project_area", areaId, area))))));
    }

    @Override
    public Mono<ProjectItem> createItem(WorkspaceAccess access, UUID projectId, ItemCommand c) {
        return editing(access, projectId, project -> {
            ProjectItem item = ProjectItem.create(projectId, draft(c));
            return requireArea(access.workspaceId(), item).then(projects.saveItem(access.workspaceId(), item))
                    .flatMap(saved -> changes.created(access, "project_item", saved.id(), saved).thenReturn(saved));
        });
    }

    @Override
    public Mono<ProjectItem> updateItem(WorkspaceAccess access, UUID projectId, UUID itemId, ItemCommand c) {
        return editing(access, projectId, project -> item(access.workspaceId(), projectId, itemId).flatMap(current -> {
            ProjectItem item = current.revise(draft(c));
            return requireArea(access.workspaceId(), item).then(projects.updateItem(access.workspaceId(), item))
                    .flatMap(saved -> changes.updated(access, "project_item", itemId, current, saved).thenReturn(saved));
        }));
    }

    @Override
    public Mono<Void> deleteItem(WorkspaceAccess access, UUID projectId, UUID itemId) {
        WorkspaceId ws = access.workspaceId();
        return editing(access, projectId, project -> item(ws, projectId, itemId)
                .flatMap(item -> payments.itemHasMovements(ws, itemId).flatMap(used -> used
                        ? Mono.<Void>error(new ConflictException("ITEM_HAS_PAYMENTS", "El trabajo tiene pagos registrados o programados"))
                        : projects.markItemDeleted(ws, itemId, clock.instant())
                                .then(Mono.defer(() -> changes.deleted(access, "project_item", itemId, item))))));
    }

    private <T> Mono<T> editing(WorkspaceAccess access, UUID projectId, Function<Project, Mono<T>> action) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(projects.findByIdForUpdate(access.workspaceId(), projectId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El proyecto")))
                    .flatMap(action));
        });
    }

    private Mono<ProjectArea> area(WorkspaceId ws, UUID projectId, UUID areaId) {
        return projects.findAreas(ws, projectId).filter(a -> a.id().equals(areaId)).next()
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El área")));
    }

    private Mono<ProjectItem> item(WorkspaceId ws, UUID projectId, UUID itemId) {
        return projects.findItems(ws, projectId).filter(i -> i.id().equals(itemId)).next()
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El trabajo")));
    }

    private Mono<Void> requireArea(WorkspaceId ws, ProjectItem item) {
        if (item.areaId() == null) {
            return Mono.empty();
        }
        return projects.findAreas(ws, item.projectId()).any(a -> a.id().equals(item.areaId()))
                .flatMap(found -> found ? Mono.empty()
                        : Mono.error(new BusinessRuleException("ITEM_NOT_IN_PROJECT", "El área no pertenece al proyecto")));
    }

    private static ItemDraft draft(ItemCommand c) {
        return new ItemDraft(c.name(), c.areaId(), c.budgetAmount(), c.startDate(), c.endDate(), c.sortOrder());
    }
}
