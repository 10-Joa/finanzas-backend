package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Los correos con una invitación, sea para entrar o para quedarse con el espacio: comparten sus límites. */
@Component
class InvitationMail {

    private static final Logger log = LoggerFactory.getLogger(InvitationMail.class);

    /** Correos al día: que nadie use las invitaciones para llenar buzones ajenos ni agotar la cuota de envío. */
    private static final int MAX_PER_INVITER = 20;
    private static final int MAX_PER_RECIPIENT = 3;

    private final RequestLimiter perInviter;
    private final RequestLimiter perRecipient;
    private final SendEmailPort email;
    private final EmailQuota quota;

    InvitationMail(SendEmailPort email, EmailQuota quota, Clock clock) {
        this.perInviter = new RequestLimiter(clock, MAX_PER_INVITER, Duration.ofDays(1));
        this.perRecipient = new RequestLimiter(clock, MAX_PER_RECIPIENT, Duration.ofDays(1));
        this.email = email;
        this.quota = quota;
    }

    boolean allowed(UserId actor, EmailAddress address) {
        boolean allowed = perInviter.use(actor.value().toString()).isEmpty() && perRecipient.use(address.value()).isEmpty() && quota.tryUse();
        if (!allowed) {
            log.warn("Correo de invitación omitido: demasiados envíos user={} correo={}", actor.value(), Masks.email(address.value()));
        }
        return allowed;
    }

    /** {@code true} si el servidor de correo lo aceptó. Falla si no se pudo enviar. */
    Mono<Boolean> send(EmailMessage message) {
        return email.send(message).doOnError(error -> log.error("No se pudo enviar el correo de invitación correo={}", Masks.email(message.to()), error));
    }
}
