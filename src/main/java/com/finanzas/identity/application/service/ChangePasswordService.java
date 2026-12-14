package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ChangePasswordUseCase;
import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.PasswordPolicy;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ChangePasswordService implements ChangePasswordUseCase {

    private static final Logger log = LoggerFactory.getLogger(ChangePasswordService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordHasher hasher;
    private final TransactionRunner tx;
    private final Clock clock;

    ChangePasswordService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordHasher hasher,
                          TransactionRunner tx, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.hasher = hasher;
        this.tx = tx;
        this.clock = clock;
    }

    /** Verifica la actual, guarda la nueva y anula todos los refresh tokens (hay que volver a iniciar sesión). */
    @Override
    public Mono<Void> change(UserId userId, String currentPassword, String newPassword) {
        return Mono.defer(() -> {
            if (currentPassword == null || currentPassword.isEmpty()) {
                throw new ValidationException("currentPassword", "La contraseña actual es obligatoria");
            }
            PasswordPolicy.validate(newPassword, "newPassword");
            Instant now = clock.instant();
            return users.findById(userId)
                    .switchIfEmpty(Mono.error(new NotFoundException("El usuario")))
                    .flatMap(user -> hasher.matches(currentPassword, user.passwordHash()).flatMap(matches -> {
                        if (!matches) {
                            return Mono.<Void>error(new BusinessRuleException("CURRENT_PASSWORD_INCORRECT", "La contraseña actual no coincide"));
                        }
                        return hasher.hash(newPassword).flatMap(hash -> tx.inTransaction(
                                users.updatePasswordHash(userId, hash)
                                        .then(refreshTokens.revokeAllForUser(userId, now))
                                        .doOnSuccess(done -> log.info("Contraseña cambiada user={}", userId.value()))));
                    }));
        });
    }
}
