package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.GetWorkspaceQuery;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class GetWorkspaceService implements GetWorkspaceQuery {

    private final WorkspaceAccessService access;
    private final WorkspaceRepository workspaces;

    GetWorkspaceService(WorkspaceAccessService access, WorkspaceRepository workspaces) {
        this.access = access;
        this.workspaces = workspaces;
    }

    @Override
    public Mono<WorkspaceView> get(UserId userId, WorkspaceId workspaceId) {
        return access.require(userId, workspaceId, Role.VIEWER)
                .flatMap(membership -> workspaces.findById(workspaceId)
                        .map(workspace -> new WorkspaceView(workspace, membership.role())))
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")));
    }
}
