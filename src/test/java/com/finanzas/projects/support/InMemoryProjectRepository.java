package com.finanzas.projects.support;

import com.finanzas.projects.application.port.out.ProjectRepository;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectArea;
import com.finanzas.projects.domain.ProjectItem;
import com.finanzas.projects.domain.ProjectStatus;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryProjectRepository implements ProjectRepository {

    private final Map<UUID, Project> projects = new LinkedHashMap<>();
    private final Map<UUID, ProjectArea> areas = new LinkedHashMap<>();
    private final Map<UUID, ProjectItem> items = new LinkedHashMap<>();

    @Override
    public Mono<Project> save(Project project) {
        return put(projects, project.id(), project);
    }

    @Override
    public Mono<Project> update(Project project) {
        return put(projects, project.id(), project);
    }

    @Override
    public Flux<Project> findAll(WorkspaceId workspaceId, ProjectStatus status) {
        return Flux.fromIterable(projects.values()).filter(p -> p.workspaceId().equals(workspaceId))
                .filter(p -> status == null || p.status() == status);
    }

    @Override
    public Mono<Project> findById(WorkspaceId workspaceId, UUID id) {
        return findAll(workspaceId, null).filter(p -> p.id().equals(id)).next();
    }

    @Override
    public Mono<Project> findByIdForUpdate(WorkspaceId workspaceId, UUID id) {
        return findById(workspaceId, id);
    }

    @Override
    public Mono<Void> markDeleted(WorkspaceId workspaceId, UUID id, Instant at) {
        return Mono.fromRunnable(() -> projects.remove(id));
    }

    @Override
    public Flux<ProjectArea> findAreas(WorkspaceId workspaceId, UUID projectId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(areas.values()))).filter(a -> a.projectId().equals(projectId));
    }

    @Override
    public Mono<ProjectArea> saveArea(WorkspaceId workspaceId, ProjectArea area) {
        return put(areas, area.id(), area);
    }

    @Override
    public Mono<ProjectArea> updateArea(WorkspaceId workspaceId, ProjectArea area) {
        return put(areas, area.id(), area);
    }

    @Override
    public Mono<Void> markAreaDeleted(WorkspaceId workspaceId, UUID areaId, Instant at) {
        return Mono.fromRunnable(() -> areas.remove(areaId));
    }

    @Override
    public Flux<ProjectItem> findItems(WorkspaceId workspaceId, UUID projectId) {
        return Flux.defer(() -> Flux.fromIterable(List.copyOf(items.values()))).filter(i -> i.projectId().equals(projectId));
    }

    @Override
    public Mono<ProjectItem> saveItem(WorkspaceId workspaceId, ProjectItem item) {
        return put(items, item.id(), item);
    }

    @Override
    public Mono<ProjectItem> updateItem(WorkspaceId workspaceId, ProjectItem item) {
        return put(items, item.id(), item);
    }

    @Override
    public Mono<Void> markItemDeleted(WorkspaceId workspaceId, UUID itemId, Instant at) {
        return Mono.fromRunnable(() -> items.remove(itemId));
    }

    private static <T> Mono<T> put(Map<UUID, T> map, UUID id, T value) {
        return Mono.fromSupplier(() -> {
            map.put(id, value);
            return value;
        });
    }
}
