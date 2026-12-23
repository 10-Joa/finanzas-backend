package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.PasswordResetToken;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

public interface PasswordResetTokenRepository {

    Mono<PasswordResetToken> save(PasswordResetToken token);

    Mono<PasswordResetToken> findByHash(String tokenHash);

    Mono<Void> markUsed(UUID id, Instant at);

    /** Borra los que vencieron antes de {@code before}. */
    Mono<Long> deleteExpired(Instant before);
}
