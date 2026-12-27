package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Dejar un espacio: eliminarlo (con unos días para arrepentirse), pasarlo a otro miembro o salir de él. Exige la contraseña. */
public interface DeleteWorkspaceUseCase {

    Mono<WorkspaceView> request(UserId owner, WorkspaceId workspaceId, String password);

    Mono<WorkspaceView> cancel(UserId owner, WorkspaceId workspaceId);

    /** En el momento: el elegido pasa a ser el dueño y quien lo pide sale. */
    Mono<Void> transfer(UserId owner, WorkspaceId workspaceId, String password, UUID newOwnerId);

    Mono<Void> leave(UserId member, WorkspaceId workspaceId, String password);

    /** Borra los espacios cuyo plazo ya pasó y dice cuántos. */
    Mono<Long> eraseDue();
}
