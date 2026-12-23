package com.finanzas.imports.application.port.in;

import reactor.core.publisher.Mono;

/** Borra los lotes que nadie confirmó. */
public interface CleanUpImportsUseCase {

    /** Devuelve cuántos borró. */
    Mono<Long> cleanUp();
}
