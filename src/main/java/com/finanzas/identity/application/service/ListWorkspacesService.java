package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ListWorkspacesQuery;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.shared.domain.UserId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
class ListWorkspacesService implements ListWorkspacesQuery {

    private final WorkspaceRepository workspaces;

    ListWorkspacesService(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public Flux<WorkspaceView> list(UserId userId) {
        return workspaces.findByMember(userId).map(item -> new WorkspaceView(item.workspace(), item.role()));
    }
}
