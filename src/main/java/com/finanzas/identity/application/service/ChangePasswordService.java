package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ChangePasswordUseCase;
import com.finanzas.identity.application.port.out.LoginAttemptTracker;
import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.PasswordPolicy;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ChangePasswordService implements ChangePasswordUseCase {

    private static final Logger log = LoggerFactory.getLogger(ChangePasswordService.class);

    /** Con un token robado se podría adivinar la contraseña actual. */
    private static final int MAX_ATTEMPTS = 10;

    private final RequestLimiter attempts;
    private final PasswordResetTokenRepository resetTokens;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher hasher;
    private final TransactionRunner tx;
    private final Clock clock;
    private final LoginAttemptTracker logins;

    ChangePasswordService(PasswordResetTokenRepository resetTokens, UserRepository users, RefreshTokenRepository refreshTokens, PasswordHasher hasher,
                          TransactionRunner tx, Clock clock, LoginAttemptTracker logins) {
        this.attempts = new RequestLimiter(clock, MAX_ATTEMPTS, Duration.ofMinutes(15));
        this.resetTokens = resetTokens;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.hasher = hasher;
        this.tx = tx;
        this.clock = clock;
        this.logins = logins;
    }

    /** Verifica la actual, guarda la nueva y anula todos los refresh tokens (hay que volver a iniciar sesión). */
    @Override
    public Mono<Void> change(UserId userId, String currentPassword, String newPassword) {
        return Mono.defer(() -> {
            if (currentPassword == null || currentPassword.isEmpty()) {
                throw new ValidationException("currentPassword", "La contraseña actual es obligatoria");
            }
            PasswordPolicy.validate(newPassword, "newPassword");
            attempts.use(userId.value().toString()).ifPresent(wait -> {
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                        "Demasiados intentos. Espera un momento antes de volver a intentar", Math.max(1, wait.toSeconds()));
            });
            Instant now = clock.instant();
            return users.findById(userId)
                    .switchIfEmpty(Mono.error(new NotFoundException("El usuario")))
                    .flatMap(user -> hasher.matches(currentPassword, user.passwordHash()).flatMap(matches -> {
                        if (!matches) {
                            return Mono.<Void>error(new BusinessRuleException("CURRENT_PASSWORD_INCORRECT", "La contraseña actual no coincide"));
                        }
                        return hasher.hash(newPassword).flatMap(hash -> tx.inTransaction(
                                // Primero el usuario y después sus sesiones: espera a las que se estén abriendo y las cierra también
                                users.updatePasswordHash(userId, hash)
                                        .then(Mono.defer(() -> resetTokens.revokeAllForUser(userId, now)))
                                        .then(refreshTokens.revokeAllForUser(userId, now))
                                        .doOnSuccess(done -> log.info("Contraseña cambiada user={}", userId.value())))
                                // Hay que volver a entrar: demostró que sabe la contraseña, así que un bloqueo previo no se lo impide
                                .doOnSuccess(done -> logins.reset(user.email().value())));
                    }));
        });
    }
}
