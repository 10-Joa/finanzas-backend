package com.finanzas.identity.application.port.out;

import reactor.core.publisher.Mono;

/** Hash de contraseñas. El cálculo es costoso, por eso devuelve Mono (se ejecuta fuera del hilo reactivo). */
public interface PasswordHasher {

    Mono<String> hash(String rawPassword);

    Mono<Boolean> matches(String rawPassword, String hash);
}
