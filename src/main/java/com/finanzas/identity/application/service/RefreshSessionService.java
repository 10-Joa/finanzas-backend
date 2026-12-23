package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.RefreshSessionUseCase;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.UnauthorizedException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class RefreshSessionService implements RefreshSessionUseCase {

    private static final Logger log = LoggerFactory.getLogger(RefreshSessionService.class);

    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final OpaqueTokens opaqueTokens;
    private final SessionIssuer sessions;
    private final TransactionRunner tx;
    private final Clock clock;

    RefreshSessionService(RefreshTokenRepository refreshTokens, UserRepository users, OpaqueTokens opaqueTokens,
                          SessionIssuer sessions, TransactionRunner tx, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.opaqueTokens = opaqueTokens;
        this.sessions = sessions;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public Mono<AuthSession> refresh(String refreshToken) {
        return Mono.defer(() -> {
            if (refreshToken == null || refreshToken.isBlank()) {
                throw new ValidationException("refreshToken", "El refresh token es obligatorio");
            }
            Instant now = clock.instant();
            return refreshTokens.findByHash(opaqueTokens.hash(refreshToken))
                    .switchIfEmpty(Mono.error(invalid()))
                    .flatMap(token -> {
                        if (token.isRevoked()) {
                            return reuseDetected(token, now);
                        }
                        if (token.isExpired(now)) {
                            return Mono.<AuthSession>error(invalid());
                        }
                        return rotate(token, now);
                    });
        });
    }

    /** Un token ya usado vuelve a presentarse: se asume que fue copiado y se cierran todas las sesiones del usuario. */
    private Mono<AuthSession> reuseDetected(RefreshToken token, Instant now) {
        if (token.wasRotated()) {
            log.warn("Refresh token reutilizado: se cierran todas las sesiones de user={}", token.userId().value());
            return tx.inTransaction(users.findByIdForUpdate(token.userId())
                            .then(Mono.defer(() -> refreshTokens.revokeAllForUser(token.userId(), now))))
                    .then(Mono.<AuthSession>error(invalid()));
        }
        return Mono.<AuthSession>error(invalid());
    }

    /** Reserva a la persona: si a la vez cambia su contraseña, la sesión nueva no puede escapar del cierre de todas. */
    private Mono<AuthSession> rotate(RefreshToken token, Instant now) {
        return tx.inTransaction(users.findByIdForUpdate(token.userId())
                .switchIfEmpty(Mono.error(invalid()))
                .flatMap(user -> {
                    if (!user.isEnabled()) {
                        return Mono.<AuthSession>error(new ForbiddenException("AUTH_ACCOUNT_DISABLED", "La cuenta está deshabilitada"));
                    }
                    UUID newId = UUID.randomUUID();
                    // Primero se anula: si llegan dos renovaciones con el mismo token, solo una lo consigue.
                    return refreshTokens.revoke(token.id(), newId, now)
                            .flatMap(revoked -> revoked ? sessions.open(user, newId, token.sessionStartedAt())
                                    : Mono.<AuthSession>error(invalid()));
                }));
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("AUTH_REFRESH_INVALID", "El refresh token es inválido, venció o ya se usó");
    }
}
