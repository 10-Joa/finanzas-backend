package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Cambia un refresh token por un par nuevo (rotación: el usado queda anulado). */
public interface RefreshSessionUseCase {

    Mono<AuthSession> refresh(String refreshToken);
}
