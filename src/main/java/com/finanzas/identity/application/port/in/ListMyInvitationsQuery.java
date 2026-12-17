package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Flux;

/** Invitaciones pendientes dirigidas al correo de la persona (omite las de espacios a los que ya pertenece). */
public interface ListMyInvitationsQuery {

    Flux<InvitationPreviewView> list(UserId userId);
}
