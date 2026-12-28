package com.finanzas.projects.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.projects.adapter.in.web.dto.PaymentPlanRequest;
import com.finanzas.projects.adapter.in.web.dto.ProjectAreaRequest;
import com.finanzas.projects.adapter.in.web.dto.ProjectAreaResponse;
import com.finanzas.projects.adapter.in.web.dto.ProjectItemRequest;
import com.finanzas.projects.adapter.in.web.dto.ProjectItemResponse;
import com.finanzas.projects.adapter.in.web.dto.ProjectPaymentRequest;
import com.finanzas.projects.adapter.in.web.dto.ProjectRequest;
import com.finanzas.projects.adapter.in.web.dto.ProjectResponse;
import com.finanzas.projects.adapter.in.web.dto.ProjectSummaryResponse;
import com.finanzas.projects.adapter.in.web.dto.ProjectTransactionResponse;
import com.finanzas.projects.application.port.in.AreaCommand;
import com.finanzas.projects.application.port.in.ItemCommand;
import com.finanzas.projects.application.port.in.ManageAreasAndItemsUseCase;
import com.finanzas.projects.application.port.in.ManageProjectsUseCase;
import com.finanzas.projects.application.port.in.PaymentPlanCommand;
import com.finanzas.projects.application.port.in.ProjectCommand;
import com.finanzas.projects.application.port.in.ProjectPaymentCommand;
import com.finanzas.projects.application.port.in.ProjectPaymentsUseCase;
import com.finanzas.projects.application.port.in.ProjectsQuery;
import com.finanzas.shared.web.CurrentWorkspace;
import com.finanzas.shared.web.IdempotencyKeys;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de proyectos. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/projects")
class ProjectController {

    private final ManageProjectsUseCase manage;
    private final ProjectsQuery query;
    private final ManageAreasAndItemsUseCase details;
    private final ProjectPaymentsUseCase payments;

    ProjectController(ManageProjectsUseCase manage, ProjectsQuery query, ManageAreasAndItemsUseCase details,
                      ProjectPaymentsUseCase payments) {
        this.manage = manage;
        this.query = query;
        this.details = details;
        this.payments = payments;
    }

    @GetMapping
    Flux<ProjectResponse> list(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String status) {
        return query.list(access, status).map(ProjectResponse::of);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ProjectResponse> create(@CurrentWorkspace WorkspaceAccess access, @Valid @RequestBody ProjectRequest body) {
        return manage.create(access, toCommand(body)).map(ProjectResponse::of);
    }

    @GetMapping("/{projectId}")
    Mono<ProjectResponse> get(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId) {
        return query.get(access, projectId).map(ProjectResponse::of);
    }

    @PutMapping("/{projectId}")
    Mono<ProjectResponse> update(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                 @Valid @RequestBody ProjectRequest body) {
        return manage.update(access, projectId, toCommand(body)).map(ProjectResponse::of);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> delete(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId) {
        return manage.delete(access, projectId);
    }

    @GetMapping("/{projectId}/summary")
    Mono<ProjectSummaryResponse> summary(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId) {
        return query.summary(access, projectId).map(ProjectSummaryResponse::of);
    }

    @PostMapping("/{projectId}/areas")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ProjectAreaResponse> createArea(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                         @Valid @RequestBody ProjectAreaRequest body) {
        return details.createArea(access, projectId, new AreaCommand(body.name(), body.sortOrder())).map(ProjectAreaResponse::of);
    }

    @PutMapping("/{projectId}/areas/{areaId}")
    Mono<ProjectAreaResponse> updateArea(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                         @PathVariable UUID areaId, @Valid @RequestBody ProjectAreaRequest body) {
        return details.updateArea(access, projectId, areaId, new AreaCommand(body.name(), body.sortOrder()))
                .map(ProjectAreaResponse::of);
    }

    @DeleteMapping("/{projectId}/areas/{areaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> deleteArea(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId, @PathVariable UUID areaId) {
        return details.deleteArea(access, projectId, areaId);
    }

    @PostMapping("/{projectId}/items")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ProjectItemResponse> createItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                         @Valid @RequestBody ProjectItemRequest body) {
        return details.createItem(access, projectId, toCommand(body)).map(ProjectItemResponse::of);
    }

    @PutMapping("/{projectId}/items/{itemId}")
    Mono<ProjectItemResponse> updateItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                         @PathVariable UUID itemId, @Valid @RequestBody ProjectItemRequest body) {
        return details.updateItem(access, projectId, itemId, toCommand(body)).map(ProjectItemResponse::of);
    }

    @DeleteMapping("/{projectId}/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> deleteItem(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId, @PathVariable UUID itemId) {
        return details.deleteItem(access, projectId, itemId);
    }

    /** {@code Idempotency-Key} (opcional): igual que en {@code POST /transactions}. */
    @PostMapping("/{projectId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ProjectTransactionResponse> pay(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                         @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                         @Valid @RequestBody ProjectPaymentRequest b) {
        return payments.pay(access, projectId, new ProjectPaymentCommand(b.amount(), b.accountId(), b.date(),
                b.projectItemId(), b.note(), b.status(), b.exchangeRate()), IdempotencyKeys.fromClient(idempotencyKey)).map(ProjectTransactionResponse::of);
    }

    @PostMapping("/{projectId}/payment-plan")
    @ResponseStatus(HttpStatus.CREATED)
    Flux<ProjectTransactionResponse> schedule(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID projectId,
                                              @Valid @RequestBody PaymentPlanRequest b) {
        return payments.schedule(access, projectId, new PaymentPlanCommand(b.accountId(), b.projectItemId(),
                b.payments().stream().map(p -> new PaymentPlanCommand.Entry(p.amount(), p.date())).toList(), b.exchangeRate()))
                .map(ProjectTransactionResponse::of);
    }

    private static ProjectCommand toCommand(ProjectRequest b) {
        return new ProjectCommand(b.name(), b.status(), b.budgetTotal(), b.location(), b.responsible(), b.startDate(),
                b.endDate(), b.note());
    }

    private static ItemCommand toCommand(ProjectItemRequest b) {
        return new ItemCommand(b.name(), b.areaId(), b.budgetAmount(), b.startDate(), b.endDate(), b.sortOrder());
    }
}
