package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.shared.application.RequestLimiter;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Correos al día, entre todas las personas, de lo que cualquiera puede provocar: confirmaciones e invitaciones. Queda por
 * debajo de lo que admite el proveedor para que nadie deje sin envíos a la recuperación de contraseña, que no pasa por aquí.
 */
@Component
class EmailQuota {

    private static final Logger log = LoggerFactory.getLogger(EmailQuota.class);

    private final RequestLimiter limiter;

    EmailQuota(IdentityProperties properties, Clock clock) {
        this.limiter = new RequestLimiter(clock, properties.dailyEmails(), Duration.ofDays(1));
    }

    /** Anota un envío; {@code false} si hoy ya no caben más. */
    boolean tryUse() {
        return limiter.use("todos").map(wait -> {
            log.warn("Cupo diario de correos agotado: no salen confirmaciones ni invitaciones durante {} min", wait.toMinutes());
            return false;
        }).orElse(true);
    }
}
