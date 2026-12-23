package com.finanzas.projects.application.port.out;

import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.projects.domain.ProjectStatus;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Proyectos, áreas y trabajos. Lo borrado no se devuelve nunca. */
public interface ProjectRepository {

    Mono<Project> save(Project project);

    Mono<Project> update(Project project);

    Flux<Project> findAll(WorkspaceId workspaceId, ProjectStatus status);

    Mono<Project> findById(WorkspaceId workspaceId, UUID id);

    /** Bloquea el proyecto hasta el final de la transacción: nadie le agrega pagos, áreas ni trabajos mientras tanto. */
    Mono<Project> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at);

    Flux<ProjectArea> findAreas(WorkspaceId workspaceId, UUID projectId);

    Mono<ProjectArea> saveArea(WorkspaceId workspaceId, ProjectArea area);

    Mono<ProjectArea> updateArea(WorkspaceId workspaceId, ProjectArea area);

    Mono<Void> markAreaDeleted(WorkspaceId workspaceId, UUID areaId, Instant at);

    Flux<ProjectItem> findItems(WorkspaceId workspaceId, UUID projectId);

    Mono<ProjectItem> saveItem(WorkspaceId workspaceId, ProjectItem item);

    Mono<ProjectItem> updateItem(WorkspaceId workspaceId, ProjectItem item);

    Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at);
}
