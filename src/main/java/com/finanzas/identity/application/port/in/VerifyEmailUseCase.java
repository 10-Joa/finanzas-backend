package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Confirmar que el correo de una cuenta es de quien la usa. */
public interface VerifyEmailUseCase {

    /** Con el token recibido por correo. Si la cuenta ya estaba confirmada, termina bien sin hacer nada. */
    Mono<Void> verify(UserId userId, String token);

    /** Envía otro enlace. {@code false} si no salió o la cuenta ya estaba confirmada. */
    Mono<Boolean> resend(UserId userId);
}
