package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.ForgotPasswordUseCase;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.PasswordResetToken;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.domain.Masks;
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
class ForgotPasswordService implements ForgotPasswordUseCase {

    private static final Logger log = LoggerFactory.getLogger(ForgotPasswordService.class);

    /** Correos por hora a una misma dirección: nadie puede llenarle el buzón a otra persona. */
    private static final int MAX_PER_EMAIL = 5;

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final OpaqueTokens opaqueTokens;
    private final SendEmailPort email;
    private final IdentityProperties properties;
    private final Clock clock;
    private final RequestLimiter perEmail;

    ForgotPasswordService(UserRepository users, PasswordResetTokenRepository resetTokens, OpaqueTokens opaqueTokens,
                          SendEmailPort email, IdentityProperties properties, Clock clock) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.opaqueTokens = opaqueTokens;
        this.email = email;
        this.properties = properties;
        this.clock = clock;
        this.perEmail = new RequestLimiter(clock, MAX_PER_EMAIL, Duration.ofHours(1));
    }

    /** Siempre termina bien: no revela si el correo está registrado. Un fallo al enviar se registra pero no se muestra. */
    @Override
    public Mono<Void> requestReset(String rawEmail) {
        return Mono.defer(() -> {
            EmailAddress address;
            try {
                address = new EmailAddress(rawEmail);
            } catch (ValidationException e) {
                return Mono.<Void>empty();
            }
            if (perEmail.use(address.value()).isPresent()) {
                log.warn("Recuperación de contraseña omitida: demasiadas solicitudes correo={}", Masks.email(address.value()));
                return Mono.<Void>empty();   // responde igual que siempre: no revela nada
            }
            return users.findByEmail(address)
                    .filter(User::isEnabled)
                    .flatMap(user -> issueAndSend(user, address))
                    .onErrorResume(error -> {
                        log.error("No se pudo procesar la recuperación de contraseña", error);
                        return Mono.empty();
                    })
                    .then();
        });
    }

    private Mono<Void> issueAndSend(User user, EmailAddress address) {
        Instant now = clock.instant();
        String plain = opaqueTokens.generate();
        PasswordResetToken token = new PasswordResetToken(UUID.randomUUID(), user.id(), opaqueTokens.hash(plain),
                now.plus(properties.resetTokenTtl()), null);
        String link = properties.frontendUrl() + "/reset-password#token=" + plain;
        String body = "Hola " + user.name() + ",\n\n"
                + "Recibimos una solicitud para cambiar tu contraseña. Abre este enlace para elegir una nueva "
                + "(vale 1 hora y se usa una sola vez):\n\n" + link + "\n\n"
                + "Si no fuiste tú, ignora este mensaje: tu contraseña no cambia.\n";
        log.info("Recuperación de contraseña solicitada user={} correo={}", user.id().value(), Masks.email(address.value()));
        return resetTokens.save(token)
                .then(email.send(new EmailMessage(address.value(), "Recupera tu contraseña", body)));
    }
}
