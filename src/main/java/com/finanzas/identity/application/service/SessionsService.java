package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.CleanUpSessionsUseCase;
import com.finanzas.identity.application.port.in.ManageSessionsUseCase;
import com.finanzas.identity.application.port.out.EmailVerificationTokenRepository;
import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class SessionsService implements ManageSessionsUseCase, CleanUpSessionsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SessionsService.class);
    /**
     * Un refresh token ya renovado se conserva mientras no venza, aunque no sirva: si alguien lo presenta, es que fue
     * copiado y se cierran todas las sesiones.
     */
    private static final Duration KEEP_EXPIRED = Duration.ofDays(1);

    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final EmailVerificationTokenRepository verificationTokens;
    private final UserRepository users;
    private final TransactionRunner tx;
    private final Clock clock;

    SessionsService(RefreshTokenRepository refreshTokens, PasswordResetTokenRepository resetTokens,
                    EmailVerificationTokenRepository verificationTokens, UserRepository users, TransactionRunner tx, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
        this.verificationTokens = verificationTokens;
        this.users = users;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public Flux<ActiveSession> list(UserId userId) {
        return refreshTokens.findActive(userId);
    }

    @Override
    public Mono<Void> close(UserId userId, UUID sessionId) {
        return refreshTokens.close(userId, sessionId, clock.instant())
                .flatMap(closed -> closed ? Mono.<Void>empty() : Mono.error(() -> new NotFoundException("La sesión")))
                .doOnSuccess(done -> log.info("Sesión cerrada user={} sesión={}", userId.value(), sessionId));
    }

    /** Reserva a la persona: una sesión que se esté renovando a la vez también se cierra. */
    @Override
    public Mono<Void> closeOthers(UserId userId, UUID currentId) {
        return tx.inTransaction(users.findByIdForUpdate(userId)
                        .then(Mono.defer(() -> refreshTokens.closeOthers(userId, currentId, clock.instant()))))
                .doOnSuccess(done -> log.info("Sesiones de otros dispositivos cerradas user={}", userId.value()));
    }

    @Override
    public Mono<Long> cleanUp() {
        return Mono.defer(() -> {
            Instant before = clock.instant().minus(KEEP_EXPIRED);
            return Flux.concat(refreshTokens.deleteExpired(before), resetTokens.deleteExpired(before), verificationTokens.deleteExpired(before))
                    .reduce(0L, Long::sum);
        });
    }
}
