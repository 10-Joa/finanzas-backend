package com.finanzas.identity.adapter.out.security;

import com.finanzas.identity.application.port.out.PasswordHasher;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Hash de contraseñas con el codificador delegante de Spring Security (hoy bcrypt; el hash guarda su prefijo,
 * así se puede migrar a otro algoritmo sin romper las contraseñas existentes). El cálculo es costoso: corre
 * en el scheduler de tareas bloqueantes para no frenar el hilo reactivo.
 */
@Component
class DelegatingPasswordHasher implements PasswordHasher {

    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Override
    public Mono<String> hash(String rawPassword) {
        return Mono.fromCallable(() -> encoder.encode(rawPassword)).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Boolean> matches(String rawPassword, String hash) {
        return Mono.fromCallable(() -> encoder.matches(rawPassword, hash)).subscribeOn(Schedulers.boundedElastic());
    }
}
