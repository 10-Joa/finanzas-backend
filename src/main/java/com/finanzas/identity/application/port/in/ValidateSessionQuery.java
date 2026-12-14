package com.finanzas.identity.application.port.in;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** ¿La sesión de un access token sigue vigente? Es lo que permite anular un token antes de que venza. */
public interface ValidateSessionQuery {

    Mono<Boolean> isActive(UUID sessionId);
}
