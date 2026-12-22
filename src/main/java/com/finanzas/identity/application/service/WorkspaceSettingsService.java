package com.finanzas.identity.application.service;

import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.shared.domain.WorkspaceId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class WorkspaceSettingsService implements WorkspaceSettingsProvider {

    private final WorkspaceRepository workspaces;

    WorkspaceSettingsService(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public Mono<WorkspaceSettings> find(WorkspaceId workspaceId) {
        return workspaces.findById(workspaceId)
                .map(workspace -> new WorkspaceSettings(workspace.id(), workspace.baseCurrency(), workspace.timezone()));
    }
}
