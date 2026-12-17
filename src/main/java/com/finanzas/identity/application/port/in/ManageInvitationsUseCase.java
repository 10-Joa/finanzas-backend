package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Invitaciones de un espacio: listar las pendientes y revocar una. Solo el dueño. */
public interface ManageInvitationsUseCase {

    Flux<InvitationView> listPending(UserId actor, WorkspaceId workspaceId);

    /** Solo se revoca una invitación pendiente; si no existe en el espacio o ya no está pendiente responde 404. */
    Mono<Void> revoke(UserId actor, WorkspaceId workspaceId, UUID invitationId);
}
