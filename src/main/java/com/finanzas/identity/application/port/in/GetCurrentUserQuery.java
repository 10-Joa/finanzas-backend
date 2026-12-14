package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Datos del usuario autenticado. */
public interface GetCurrentUserQuery {

    Mono<UserView> get(UserId userId);
}
