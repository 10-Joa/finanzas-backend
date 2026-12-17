package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Acepta una invitación. Exige sesión con el MISMO correo de la invitación. Devuelve el espacio con el rol obtenido. */
public interface AcceptInvitationUseCase {

    Mono<WorkspaceView> accept(UserId userId, String token);
}
