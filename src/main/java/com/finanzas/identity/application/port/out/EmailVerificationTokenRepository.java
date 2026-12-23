package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.EmailVerificationToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import reactor.core.publisher.Mono;

public interface EmailVerificationTokenRepository {

    Mono<EmailVerificationToken> save(EmailVerificationToken token);

    /** Lo gasta. {@code false} si no existe, es de otra cuenta, venció o ya se usó. */
    Mono<Boolean> consume(UserId userId, String tokenHash, Instant at);

    /** Borra los que vencieron antes de {@code before}. */
    Mono<Long> deleteExpired(Instant before);
}
