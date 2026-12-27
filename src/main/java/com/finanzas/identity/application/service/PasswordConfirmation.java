package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Duration;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Pide la contraseña otra vez antes de eliminar una cuenta o un espacio, o de salir de él. */
@Component
class PasswordConfirmation {

    /** Con un token robado se podría adivinar la contraseña. Los intentos se cuentan juntos, sea cual sea la acción. */
    private static final int MAX_ATTEMPTS = 10;

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final RequestLimiter attempts;

    PasswordConfirmation(UserRepository users, PasswordHasher hasher, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.attempts = new RequestLimiter(clock, MAX_ATTEMPTS, Duration.ofMinutes(15));
    }

    Mono<User> confirm(UserId userId, String password) {
        return Mono.defer(() -> {
            if (password == null || password.isEmpty()) {
                throw new ValidationException("password", "La contraseña es obligatoria");
            }
            attempts.use(userId.value().toString()).ifPresent(wait -> {
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                        "Demasiados intentos. Espera un momento antes de volver a intentar", Math.max(1, wait.toSeconds()));
            });
            return users.findById(userId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                    .filterWhen(user -> hasher.matches(password, user.passwordHash()))
                    .switchIfEmpty(Mono.error(() -> new BusinessRuleException("CURRENT_PASSWORD_INCORRECT", "La contraseña no coincide")))
                    .doOnNext(user -> attempts.forget(userId.value().toString()));
        });
    }
}
