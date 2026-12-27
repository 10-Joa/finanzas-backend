package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Crea una cuenta de usuario y su espacio propio (como dueño). */
public interface RegisterUserUseCase {

    Mono<AuthSession> register(RegisterUserCommand command);

    /** timezone y baseCurrency son opcionales: sin ellos se usan los valores por defecto del servidor. */
    record RegisterUserCommand(String name, String email, String password, String timezone, String baseCurrency,
                               boolean createWorkspace) {
    }
}
