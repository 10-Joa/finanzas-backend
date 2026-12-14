package com.finanzas.identity.application.port.out;

import reactor.core.publisher.Mono;

/** Envío de correos (SMTP o solo log, según la configuración). */
public interface SendEmailPort {

    Mono<Void> send(EmailMessage message);

    record EmailMessage(String to, String subject, String body) {
    }
}
