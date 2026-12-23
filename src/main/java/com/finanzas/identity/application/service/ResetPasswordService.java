package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ResetPasswordUseCase;
import com.finanzas.identity.application.port.out.LoginAttemptTracker;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.PasswordPolicy;
import com.finanzas.identity.domain.PasswordResetToken;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ResetPasswordService implements ResetPasswordUseCase {

    private static final Logger log = LoggerFactory.getLogger(ResetPasswordService.class);

    private final PasswordResetTokenRepository resetTokens;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher hasher;
    private final OpaqueTokens opaqueTokens;
    private final TransactionRunner tx;
    private final Clock clock;
    private final LoginAttemptTracker attempts;

    ResetPasswordService(PasswordResetTokenRepository resetTokens, UserRepository users, RefreshTokenRepository refreshTokens,
                         PasswordHasher hasher, OpaqueTokens opaqueTokens, TransactionRunner tx, Clock clock,
                         LoginAttemptTracker attempts) {
        this.resetTokens = resetTokens;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.hasher = hasher;
        this.opaqueTokens = opaqueTokens;
        this.tx = tx;
        this.clock = clock;
        this.attempts = attempts;
    }

    @Override
    public Mono<Void> reset(String token, String newPassword) {
        return Mono.defer(() -> {
            PasswordPolicy.validate(newPassword, "newPassword");
            if (token == null || token.isBlank()) {
                throw new ValidationException("token", "El token es obligatorio");
            }
            Instant now = clock.instant();
            return resetTokens.findByHash(opaqueTokens.hash(token))
                    .filter(found -> found.isUsable(now))
                    .switchIfEmpty(Mono.error(ResetPasswordService::invalidLink))
                    .flatMap(found -> hasher.hash(newPassword).flatMap(hash -> tx.inTransaction(apply(found, hash, now))));
        });
    }

    /** Primero el usuario y después sus sesiones: espera a las que se estén abriendo y las cierra también. */
    private Mono<Void> apply(PasswordResetToken found, String hash, Instant now) {
        return resetTokens.consume(found.id(), now)
                .flatMap(consumed -> consumed ? users.updatePasswordHash(found.userId(), hash)
                        // El enlace solo llega a ese buzón: usarlo prueba que el correo es suyo
                        .then(Mono.defer(() -> users.markEmailVerified(found.userId(), now))) : Mono.<Void>error(invalidLink()))
                .then(Mono.defer(() -> resetTokens.revokeAllForUser(found.userId(), now)))
                .then(refreshTokens.revokeAllForUser(found.userId(), now))
                // Si alguien le bloqueó el inicio de sesión fallando a propósito, el dueño del buzón entra ya
                .then(Mono.defer(() -> users.findById(found.userId())))
                .doOnNext(user -> attempts.reset(user.email().value()))
                .then()
                .doOnSuccess(done -> log.info("Contraseña restablecida user={}", found.userId().value()));
    }

    private static NotFoundException invalidLink() {
        return new NotFoundException("TOKEN_INVALID_OR_EXPIRED", "El enlace no es válido o venció");
    }
}
