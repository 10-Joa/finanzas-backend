package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Rechaza una invitación a partir de su token (público). */
public interface DeclineInvitationUseCase {

    Mono<Void> decline(String token);
}
