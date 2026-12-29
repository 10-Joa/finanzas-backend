package com.finanzas.support;

import com.finanzas.identity.api.VerifiedEmail;
import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Para las pruebas en las que el correo ya está confirmado. */
public class AlwaysVerified implements VerifiedEmail {

    @Override
    public Mono<Void> toUpload(UserId user) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> toDownload(UserId user) {
        return Mono.empty();
    }
}
