package com.finanzas.identity.adapter.out.mail;

import com.finanzas.identity.application.port.out.SendEmailPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Modo desarrollo (app.mail.enabled=false): no envía nada; escribe el correo en el log. Así se puede copiar el enlace
 * de recuperación sin un servidor de correo. NUNCA usar en producción: el log contiene el enlace.
 */
@Component
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "false", matchIfMissing = true)
class LoggingEmailAdapter implements SendEmailPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailAdapter.class);

    @Override
    public Mono<Boolean> send(EmailMessage message) {
        return Mono.fromCallable(() -> {
            log.info("[CORREO SIMULADO] para={} asunto=\"{}\"\n{}", message.to(), message.subject(), message.text());
            return false;
        });
    }
}
