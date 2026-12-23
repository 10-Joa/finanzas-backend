package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.LoginUseCase;
import com.finanzas.identity.application.port.out.LoginAttemptTracker;
import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UnauthorizedException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class LoginService implements LoginUseCase {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);
    /** Hash de relleno: si el correo no existe igual se compara contra uno, para que tarde lo mismo y no se sepa qué correos existen. */
    private static final String DUMMY_HASH = "{bcrypt}$2b$10$k5aJl1KHE9JOMJEJl3/Obeu9L5obqi4zg5RKr5caojl1L8KPMNpa.";

    private final UserRepository users;
    private final PasswordHasher hasher;
    private final LoginAttemptTracker attempts;
    private final SessionIssuer sessions;
    private final TransactionRunner tx;

    LoginService(UserRepository users, PasswordHasher hasher, LoginAttemptTracker attempts, SessionIssuer sessions,
                 TransactionRunner tx) {
        this.users = users;
        this.hasher = hasher;
        this.attempts = attempts;
        this.sessions = sessions;
        this.tx = tx;
    }

    @Override
    public Mono<AuthSession> login(LoginCommand command) {
        return Mono.defer(() -> {
            if (command.password() == null || command.password().isEmpty()) {
                throw new ValidationException("password", "La contraseña es obligatoria");
            }
            EmailAddress email = parseEmail(command.email());
            String key = email.value();
            Optional<Duration> locked = attempts.tryAcquire(key);
            if (locked.isPresent()) {
                log.warn("Inicio de sesión bloqueado correo={}", Masks.email(key));
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                        "Demasiados intentos. Espera un momento antes de volver a intentar", Math.max(1, locked.get().toSeconds()));
            }
            return users.findByEmail(email)
                    .map(Optional::of)
                    .defaultIfEmpty(Optional.empty())
                    .flatMap(found -> {
                        String hash = found.map(User::passwordHash).orElse(DUMMY_HASH);
                        return hasher.matches(command.password(), hash).flatMap(matches -> {
                            if (found.isEmpty() || !matches) {
                                log.warn("Credenciales inválidas correo={}", Masks.email(key));
                                return Mono.<AuthSession>error(invalidCredentials());
                            }
                            return tx.inTransaction(open(found.get(), key))
                                    .doOnSuccess(s -> log.info("Inicio de sesión user={}", found.get().id().value()));
                        });
                    });
        });
    }

    /** Comprobar la contraseña tarda: si mientras tanto cambió, la anterior ya no abre sesión. */
    private Mono<AuthSession> open(User checked, String key) {
        return users.findByIdForUpdate(checked.id())
                .filter(user -> user.passwordHash().equals(checked.passwordHash()))
                .switchIfEmpty(Mono.error(LoginService::invalidCredentials))
                .flatMap(user -> {
                    if (!user.isEnabled()) {
                        return Mono.<AuthSession>error(new ForbiddenException("AUTH_ACCOUNT_DISABLED", "La cuenta está deshabilitada"));
                    }
                    attempts.reset(key);
                    return sessions.open(user);
                });
    }

    private static EmailAddress parseEmail(String raw) {
        try {
            return new EmailAddress(raw);
        } catch (ValidationException e) {
            // Un correo mal formado nunca existe: se responde igual que unas credenciales incorrectas.
            throw invalidCredentials();
        }
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("AUTH_INVALID_CREDENTIALS", "Correo o contraseña incorrectos");
    }
}
