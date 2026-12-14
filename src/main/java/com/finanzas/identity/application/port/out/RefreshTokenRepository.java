package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface RefreshTokenRepository {

    Mono<RefreshToken> save(RefreshToken token);

    Mono<RefreshToken> findByHash(String tokenHash);

    /** Anula un token; replacedBy puede ser nulo (cierre de sesión). */
    Mono<Void> revoke(UUID id, UUID replacedBy, Instant at);

    /** Si la sesión (refresh token) existe, no fue anulada y no venció. Se consulta en cada petición autenticada. */
    Mono<Boolean> isActive(UUID id);

    /** Anula todos los tokens vigentes del usuario. */
    Mono<Void> revokeAllForUser(UserId userId, Instant at);
}
