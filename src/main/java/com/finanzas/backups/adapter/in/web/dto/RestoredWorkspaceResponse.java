package com.finanzas.backups.adapter.in.web.dto;

import com.finanzas.backups.application.port.in.BackupUseCase.RestoredSpace;
import java.util.UUID;

public record RestoredWorkspaceResponse(UUID id, String name) {

    public static RestoredWorkspaceResponse of(RestoredSpace space) {
        return new RestoredWorkspaceResponse(space.id(), space.name());
    }
}
