package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Los correos con una invitación, sea para entrar o para quedarse con el espacio: comparten sus límites. */
@Component
class InvitationMail {

    private static final Logger log = LoggerFactory.getLogger(InvitationMail.class);

    private final SendingLimits limits;
    private final SendEmailPort email;
    private final EmailQuota quota;

    InvitationMail(SendEmailPort email, EmailQuota quota, Clock clock, UsageStore usage) {
        this.limits = new SendingLimits(clock, usage, "invitaciones");
        this.email = email;
        this.quota = quota;
    }

    boolean allowed(UserId actor, EmailAddress address) {
        boolean allowed = limits.allow(actor.value().toString(), address) && quota.tryUse();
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
