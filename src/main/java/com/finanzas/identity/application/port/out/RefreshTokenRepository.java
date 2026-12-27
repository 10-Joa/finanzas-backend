package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.SessionStatus;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface RefreshTokenRepository {

    Mono<RefreshToken> save(RefreshToken token);

    Mono<RefreshToken> findByHash(String tokenHash);

    /** Anula un token; replacedBy puede ser nulo (cierre de sesión). Devuelve false si ya estaba anulado. */
    Mono<Boolean> revoke(UUID id, UUID replacedBy, Instant at);

    /** Cambia por cuál se reemplazó un token ya renovado. No toca cuándo se anuló, para que el margen no se alargue. */
    Mono<Void> replaceSuccessor(UUID id, UUID replacedBy);

    /** Abierta si la sesión (refresh token) existe, no fue anulada y no venció. Se consulta en cada petición autenticada. */
    Mono<SessionStatus> status(UUID id);

    /** Las sesiones abiertas de la persona, la usada más recientemente primero. */
    Flux<ActiveSession> findActive(UserId userId);

    /** Cierra una sesión de esa persona. Devuelve false si no tiene ninguna abierta con ese id. */
    Mono<Boolean> close(UserId userId, UUID id, Instant at);

    /** Cierra todas las de la persona menos una. */
    Mono<Void> closeOthers(UserId userId, UUID keepId, Instant at);

    /** Deja abiertas las {@code keep} usadas más recientemente. */
    Mono<Void> closeOldest(UserId userId, int keep, Instant at);

    /** Borra las que vencieron antes de {@code before}. */
    Mono<Long> deleteExpired(Instant before);

    /** Anula todos los tokens vigentes del usuario. */
    Mono<Void> revokeAllForUser(UserId userId, Instant at);
}
