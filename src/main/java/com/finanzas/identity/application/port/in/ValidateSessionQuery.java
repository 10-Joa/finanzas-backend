package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.SessionStatus;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** ¿La sesión de un access token sigue vigente, y para qué? Es lo que permite anular un token antes de que venza. */
public interface ValidateSessionQuery {

    Mono<SessionStatus> status(UUID sessionId);
}
