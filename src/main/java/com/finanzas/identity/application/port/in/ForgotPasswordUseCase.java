package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Pide un enlace de recuperación. Siempre termina bien, exista o no el correo. */
public interface ForgotPasswordUseCase {

    Mono<Void> requestReset(String email);
}
