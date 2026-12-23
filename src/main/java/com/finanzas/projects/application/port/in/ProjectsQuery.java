package com.finanzas.projects.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.projects.domain.Project;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProjectsQuery {

    /** Por orden de creación; {@code status} opcional. */
    Flux<Project> list(WorkspaceAccess access, String status);

    Mono<Project> get(WorkspaceAccess access, UUID projectId);

    Mono<ProjectSummary> summary(WorkspaceAccess access, UUID projectId);
}
