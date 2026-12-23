package com.finanzas.identity.application.port.in;

import reactor.core.publisher.Mono;

/** Borra las sesiones y los enlaces (de recuperación y de confirmación del correo) que vencieron. */
public interface CleanUpSessionsUseCase {

    /** Devuelve cuántos borró. */
    Mono<Long> cleanUp();
}
