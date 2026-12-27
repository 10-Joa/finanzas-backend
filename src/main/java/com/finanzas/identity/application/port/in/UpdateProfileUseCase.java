package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Cambiar mis propios datos. Hoy, solo el nombre. */
public interface UpdateProfileUseCase {

    Mono<UserView> update(UserId userId, String name);
}
