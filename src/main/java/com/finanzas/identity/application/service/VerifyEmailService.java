package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.VerifyEmailUseCase;
import com.finanzas.identity.application.port.out.EmailVerificationTokenRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.application.UsageStore;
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

/**
 * Confirmar exige la sesión de esa misma cuenta. Si bastara el enlace, alguien podría registrarse con un correo ajeno y
 * esperar a que su dueño pulse el botón sin pensarlo.
 */
@Service
class VerifyEmailService implements VerifyEmailUseCase {

    private static final Logger log = LoggerFactory.getLogger(VerifyEmailService.class);
    /** Correos al día por cuenta: quien se registre con un correo ajeno no podrá llenarle el buzón. */
    private static final int MAX_PER_DAY = 5;

    private final UserRepository users;
    private final EmailVerificationTokenRepository tokens;
    private final OpaqueTokens opaqueTokens;
    private final EmailVerificationSender sender;
    private final TransactionRunner tx;
    private final Clock clock;
    private final RequestLimiter perUser;

    VerifyEmailService(UserRepository users, EmailVerificationTokenRepository tokens, OpaqueTokens opaqueTokens,
                       EmailVerificationSender sender, TransactionRunner tx, Clock clock, UsageStore usage) {
        this.users = users;
        this.tokens = tokens;
        this.opaqueTokens = opaqueTokens;
        this.sender = sender;
        this.tx = tx;
        this.clock = clock;
        this.perUser = RequestLimiter.remembered(usage, "confirmaciones", clock, MAX_PER_DAY, Duration.ofDays(1));
    }

    @Override
    public Mono<Void> verify(UserId userId, String token) {
        return Mono.defer(() -> {
            if (token == null || token.isBlank()) {
                throw new ValidationException("token", "El token es obligatorio");
            }
            return find(userId).filter(user -> !user.isEmailVerified()).flatMap(user -> confirm(userId, opaqueTokens.hash(token.strip())));
        });
    }

    private Mono<Void> confirm(UserId userId, String tokenHash) {
        Instant now = clock.instant();
        return tx.inTransaction(tokens.consume(userId, tokenHash, now)
                        .flatMap(consumed -> consumed ? users.markEmailVerified(userId, now)
                                : Mono.<Void>error(new NotFoundException("TOKEN_INVALID_OR_EXPIRED", "El enlace no es válido, venció o es de otra cuenta"))))
                .doOnSuccess(done -> log.info("Correo confirmado user={}", userId.value()));
    }

    @Override
    public Mono<Boolean> resend(UserId userId) {
        return find(userId).flatMap(user -> {
            if (user.isEmailVerified()) {
                return Mono.just(false);
            }
            perUser.use(userId.value().toString()).ifPresent(wait -> {
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                        "Ya pediste varios correos hoy. Revisa también la carpeta de spam", Math.max(1, wait.toSeconds()));
            });
            return sender.send(user);
        });
    }

    private Mono<User> find(UserId userId) {
        return users.findById(userId).switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")));
    }
}
