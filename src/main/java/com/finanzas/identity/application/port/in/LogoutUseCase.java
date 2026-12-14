package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Cierra la sesión anulando el refresh token. Es idempotente. */
public interface LogoutUseCase {

    Mono<Void> logout(UserId userId, String refreshToken);
}
