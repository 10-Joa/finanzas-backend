package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.PasswordResetToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface PasswordResetTokenRepository {

    Mono<PasswordResetToken> save(PasswordResetToken token);

    Mono<PasswordResetToken> findByHash(String tokenHash);

    /** Lo gasta. {@code false} si ya estaba usado o vencido: de dos usos a la vez, solo uno lo consigue. */
    Mono<Boolean> consume(UUID id, Instant at);

    /** Anula los enlaces que la persona tenga sin usar. */
    Mono<Void> revokeAllForUser(UserId userId, Instant at);

    /** Borra los que vencieron antes de {@code before}. */
    Mono<Long> deleteExpired(Instant before);
}
