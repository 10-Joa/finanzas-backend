package com.finanzas.projects.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.projects.application.port.in.ManageProjectsUseCase;
import com.finanzas.projects.application.port.in.ProjectCommand;
import com.finanzas.projects.application.port.in.ProjectSummary;
import com.finanzas.projects.application.port.in.ProjectsQuery;
import com.finanzas.projects.application.port.out.ProjectPaymentsQueryPort;
import com.finanzas.projects.application.port.out.ProjectRepository;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectDraft;
import com.finanzas.projects.domain.ProjectProgressCalculator;
import com.finanzas.projects.domain.ProjectStatus;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ProjectsService implements ManageProjectsUseCase, ProjectsQuery {

    private static final Logger log = LoggerFactory.getLogger(ProjectsService.class);

    private final ProjectRepository projects;
    private final ProjectPaymentsQueryPort payments;
    private final LedgerFacade ledger;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ProjectsService(ProjectRepository projects, ProjectPaymentsQueryPort payments, LedgerFacade ledger, TransactionRunner tx,
                    Clock clock, ChangeLog changes) {
        this.projects = projects;
        this.payments = payments;
        this.ledger = ledger;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Flux<Project> list(WorkspaceAccess access, String status) {
        return Flux.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return projects.findAll(access.workspaceId(), ProjectStatus.parseOptional(status));
        });
    }

    @Override
    public Mono<Project> get(WorkspaceAccess access, UUID projectId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return projects.findById(access.workspaceId(), projectId).switchIfEmpty(notFound());
        });
    }

    @Override
    public Mono<ProjectSummary> summary(WorkspaceAccess access, UUID projectId) {
        WorkspaceId ws = access.workspaceId();
        return get(access, projectId).flatMap(project -> Mono.zip(
                        projects.findAreas(ws, projectId).collectList(),
                        projects.findItems(ws, projectId).collectList(),
                        payments.totals(ws, projectId),
                        ledger.plannedExpensesOfProject(access, projectId).collectList())
                .map(t -> new ProjectSummary(project, ProjectProgressCalculator.calculate(project, t.getT1(), t.getT2(),
                        t.getT3().byItem(), t.getT3().withoutItem()), t.getT4())));
    }

    @Override
    public Mono<Project> create(WorkspaceAccess access, ProjectCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(projects.save(Project.create(access.workspaceId(), draft(command)))
                    .flatMap(saved -> changes.created(access, "project", saved.id(), saved).thenReturn(saved)));
        }).doOnSuccess(p -> log(access, "creado", p.id()));
    }

    @Override
    public Mono<Project> update(WorkspaceAccess access, UUID projectId, ProjectCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            return tx.inTransaction(projects.findByIdForUpdate(access.workspaceId(), projectId)
                    .switchIfEmpty(notFound())
                    .flatMap(current -> projects.update(current.revise(draft(command)))
                            .flatMap(saved -> changes.updated(access, "project", projectId, current, saved).thenReturn(saved))));
        }).doOnSuccess(p -> log(access, "actualizado", projectId));
    }

    @Override
    public Mono<Void> delete(WorkspaceAccess access, UUID projectId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            WorkspaceId ws = access.workspaceId();
            return tx.inTransaction(projects.findByIdForUpdate(ws, projectId)
                    .switchIfEmpty(notFound())
                    .flatMap(project -> payments.projectHasMovements(ws, projectId).flatMap(used -> used
                            ? Mono.<Void>error(new ConflictException("PROJECT_HAS_PAYMENTS",
                            "El proyecto tiene pagos registrados o programados; cancélalo en vez de borrarlo"))
                            : projects.markDeleted(ws, projectId, clock.instant())
                                    .then(Mono.defer(() -> changes.deleted(access, "project", projectId, project))))));
        }).doOnSuccess(done -> log(access, "borrado", projectId));
    }

    private static ProjectDraft draft(ProjectCommand c) {
        return new ProjectDraft(c.name(), ProjectStatus.parseOptional(c.status()), c.budgetTotal(), c.location(),
                c.responsible(), c.startDate(), c.endDate(), c.note());
    }

    private static <T> Mono<T> notFound() {
        return Mono.error(() -> new NotFoundException("El proyecto"));
    }

    private static void log(WorkspaceAccess access, String action, UUID projectId) {
        log.info("Proyecto {} user={} workspace={} proyecto={}", action, access.userId().value(),
                access.workspaceId().value(), projectId);
    }
}
