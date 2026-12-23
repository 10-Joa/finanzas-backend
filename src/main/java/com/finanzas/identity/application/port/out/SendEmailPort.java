package com.finanzas.identity.application.port.out;

import reactor.core.publisher.Mono;

/** Envío de correos (SMTP o solo log, según la configuración). */
public interface SendEmailPort {

    /** {@code true} si el servidor de correo lo aceptó; {@code false} si solo se escribió en el log. Falla si no se pudo enviar. */
    Mono<Boolean> send(EmailMessage message);

    /** El mismo contenido en texto y en HTML: cada programa de correo muestra el que puede. */
    record EmailMessage(String to, String subject, String text, String html) {
    }
}
