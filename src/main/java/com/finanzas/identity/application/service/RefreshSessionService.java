package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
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
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Duration;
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
    private final Duration grace;
    private final Clock clock;

    RefreshSessionService(RefreshTokenRepository refreshTokens, UserRepository users, OpaqueTokens opaqueTokens,
                          SessionIssuer sessions, TransactionRunner tx, IdentityProperties properties, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.opaqueTokens = opaqueTokens;
        this.sessions = sessions;
        this.tx = tx;
        this.grace = properties.refreshGrace();
        this.clock = clock;
    }

    @Override
    public Mono<AuthSession> refresh(String refreshToken) {
        return Mono.defer(() -> {
            if (refreshToken == null || refreshToken.isBlank()) {
                throw new ValidationException("refreshToken", "El refresh token es obligatorio");
            }
            String hash = opaqueTokens.hash(refreshToken);
            return refreshTokens.findByHash(hash)
                    .flatMap(token -> tx.inTransaction(renewReserved(token.userId(), hash)))
                    // Vacío y no error: así, si hubo que cerrar las sesiones, la transacción se confirma
                    .switchIfEmpty(Mono.error(RefreshSessionService::invalid));
        });
    }

    /**
     * Reserva a la persona y vuelve a leer el token: si a la vez se renueva con él, cambia la contraseña o se cierran las
     * sesiones, van en fila y cada una ve lo que hizo la anterior.
     */
    private Mono<AuthSession> renewReserved(UserId userId, String hash) {
        return users.findByIdForUpdate(userId)
                .flatMap(user -> refreshTokens.findByHash(hash).flatMap(token -> renew(user, token, clock.instant())));
    }

    private Mono<AuthSession> renew(User user, RefreshToken token, Instant now) {
        if (token.wasRotated()) {
            return token.wasJustRotated(now, grace) ? repeat(user, token, now) : reuseDetected(user, now);
        }
        if (token.isRevoked() || token.isExpired(now)) {
            return Mono.empty();
        }
        requireEnabled(user);
        UUID newId = UUID.randomUUID();
        return refreshTokens.revoke(token.id(), newId, now)
                .flatMap(revoked -> revoked ? sessions.open(user, newId, token.sessionStartedAt()) : Mono.empty());
    }

    /**
     * La respuesta anterior seguramente se perdió: se anula la sesión que nadie recibió y se entrega otra. Solo si esa
     * sigue siendo la última; si ya se renovó o se cerró, alguien la recibió y este token es una copia.
     */
    private Mono<AuthSession> repeat(User user, RefreshToken token, Instant now) {
        requireEnabled(user);
        UUID newId = UUID.randomUUID();
        return refreshTokens.revoke(token.replacedBy(), newId, now)
                .flatMap(revoked -> {
                    if (!revoked) {
                        return reuseDetected(user, now);
                    }
                    log.info("Renovación repetida dentro del margen user={}", user.id().value());
                    return refreshTokens.replaceSuccessor(token.id(), newId)
                            .then(Mono.defer(() -> sessions.open(user, newId, token.sessionStartedAt())));
                });
    }

    /** Un token ya usado vuelve a presentarse: se asume que fue copiado y se cierran todas las sesiones del usuario. */
    private Mono<AuthSession> reuseDetected(User user, Instant now) {
        log.warn("Refresh token reutilizado: se cierran todas las sesiones de user={}", user.id().value());
        return refreshTokens.revokeAllForUser(user.id(), now).then(Mono.empty());
    }

    private static void requireEnabled(User user) {
        if (!user.isEnabled()) {
            throw new ForbiddenException("AUTH_ACCOUNT_DISABLED", "La cuenta está deshabilitada");
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("AUTH_REFRESH_INVALID", "El refresh token es inválido, venció o ya se usó");
    }
}
