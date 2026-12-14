package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Define una contraseña nueva con el token recibido por correo. */
public interface ResetPasswordUseCase {

    Mono<Void> reset(String token, String newPassword);
}
