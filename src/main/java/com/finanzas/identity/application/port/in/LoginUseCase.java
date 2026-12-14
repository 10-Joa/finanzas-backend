package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Inicia sesión con correo y contraseña. */
public interface LoginUseCase {

    Mono<AuthSession> login(LoginCommand command);

    record LoginCommand(String email, String password) {
    }
}
