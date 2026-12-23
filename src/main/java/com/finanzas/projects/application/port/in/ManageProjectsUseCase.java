package com.finanzas.projects.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.projects.domain.Project;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface ManageProjectsUseCase {

    Mono<Project> create(WorkspaceAccess access, ProjectCommand command);

    Mono<Project> update(WorkspaceAccess access, UUID projectId, ProjectCommand command);

    /** 409 PROJECT_HAS_PAYMENTS si tiene movimientos, también programados. */
    Mono<Void> delete(WorkspaceAccess access, UUID projectId);
}
