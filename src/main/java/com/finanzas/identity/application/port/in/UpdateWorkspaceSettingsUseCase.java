package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import reactor.core.publisher.Mono;

/** Cambia los ajustes de un espacio. Solo el dueño. */
public interface UpdateWorkspaceSettingsUseCase {

    Mono<WorkspaceView> update(UserId userId, WorkspaceId workspaceId, UpdateSettingsCommand command);

    /** Todos los campos son opcionales: solo se cambian los que llegan (null = no tocar). */
    record UpdateSettingsCommand(String name, String baseCurrency, String timezone, String weekStartsOn,
                                 String cardAccountingMode, List<String> enabledModules) {
    }
}
