package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.shared.domain.UserId;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Las sesiones abiertas de la persona. {@code currentId} es la sesión con la que se hace la petición. */
public interface ManageSessionsUseCase {

    Flux<ActiveSession> list(UserId userId);

    /** Cierra una. Puede ser la actual. */
    Mono<Void> close(UserId userId, UUID sessionId);

    Mono<Void> closeOthers(UserId userId, UUID currentId);
}
