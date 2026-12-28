package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.EmailVerificationTokenRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.domain.EmailVerificationToken;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Masks;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Crea un enlace para confirmar el correo de una cuenta y lo envía. */
@Component
class EmailVerificationSender {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationSender.class);

    private final EmailVerificationTokenRepository tokens;
    private final OpaqueTokens opaqueTokens;
    private final SendEmailPort email;
    private final IdentityProperties properties;
    private final Clock clock;
    private final EmailQuota quota;

    EmailVerificationSender(EmailVerificationTokenRepository tokens, OpaqueTokens opaqueTokens, SendEmailPort email,
                            IdentityProperties properties, Clock clock, EmailQuota quota) {
        this.tokens = tokens;
        this.opaqueTokens = opaqueTokens;
        this.email = email;
        this.properties = properties;
        this.clock = clock;
        this.quota = quota;
    }

    /** {@code false} si no salió: el motivo queda en el log. */
    Mono<Boolean> send(User user) {
        return Mono.defer(() -> {
            if (!quota.tryUse()) {
                return Mono.just(false);
            }
            String plain = opaqueTokens.generate();
            String link = properties.frontendUrl() + "/verify-email#token=" + plain;
            return tokens.save(new EmailVerificationToken(UUID.randomUUID(), user.id(), opaqueTokens.hash(plain),
                            clock.instant().plus(properties.verificationTokenTtl())))
                    .then(email.send(EmailTexts.in(user.language()).verification(user.email().value(), link, properties.verificationTokenTtl())));
        }).onErrorResume(error -> {
            log.error("No se pudo enviar el correo de confirmación user={} correo={}", user.id().value(), Masks.email(user.email().value()), error);
            return Mono.just(false);
        });
    }

    /** No hace esperar a quien se registra. Si no llega, puede pedir otro. */
    Mono<Void> sendInBackground(User user) {
        return Mono.deferContextual(context -> {
            send(user).contextWrite(context).subscribe();
            return Mono.empty();
        });
    }
}
