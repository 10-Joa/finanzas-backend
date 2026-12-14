package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.PasswordHasher;
import reactor.core.publisher.Mono;

/** Hash falso y reversible ("h:" + clave) para probar sin el costo del hash real. */
public class FakePasswordHasher implements PasswordHasher {

    public static String hashOf(String raw) {
        return "h:" + raw;
    }

    @Override
    public Mono<String> hash(String rawPassword) {
        return Mono.just(hashOf(rawPassword));
    }

    @Override
    public Mono<Boolean> matches(String rawPassword, String hash) {
        return Mono.just(hashOf(rawPassword).equals(hash));
    }
}
