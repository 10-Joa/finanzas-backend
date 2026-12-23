package com.finanzas.identity.application.port.out;

import reactor.core.publisher.Mono;

/** Envío de correos (SMTP o solo log, según la configuración). */
public interface SendEmailPort {

    /**
     * {@code true} si el servidor de correo lo aceptó; {@code false} si solo se escribió en el log. Si no se pudo enviar,
     * falla con {@link EmailNotSentException}.
     */
    Mono<Boolean> send(EmailMessage message);

    /** El motivo, con los correos enmascarados y sin traza: se puede escribir en el log. */
    class EmailNotSentException extends RuntimeException {
        public EmailNotSentException(String reason) {
            super(reason, null, false, false);
        }
    }

    /** El mismo contenido en texto y en HTML: cada programa de correo muestra el que puede. */
    record EmailMessage(String to, String subject, String text, String html) {
    }
}
