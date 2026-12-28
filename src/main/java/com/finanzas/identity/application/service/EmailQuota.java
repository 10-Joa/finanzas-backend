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
 * Una parte se guarda para los avisos sin los que alguien perdería sus datos: su cuenta se va a eliminar, o quien iba a
 * quedarse con su espacio ya no puede.
 */
@Component
class EmailQuota {

    private static final Logger log = LoggerFactory.getLogger(EmailQuota.class);

    private static final int RESERVED_PART = 7;

    private final RequestLimiter limiter;
    private final RequestLimiter reserved;

    EmailQuota(IdentityProperties properties, Clock clock) {
        int kept = properties.dailyEmails() / RESERVED_PART;
        this.limiter = new RequestLimiter(clock, properties.dailyEmails() - kept, Duration.ofDays(1));
        this.reserved = new RequestLimiter(clock, kept, Duration.ofDays(1));
    }

    /** Para un aviso que evita perder datos: si el cupo de todos se agotó, usa el reservado. */
    boolean tryUseReserved() {
        return tryUse() || reserved.use("avisos").isEmpty();
    }

    /** Anota un envío; {@code false} si hoy ya no caben más. */
    boolean tryUse() {
        return limiter.use("todos").map(wait -> {
            log.warn("Cupo diario de correos agotado: no salen confirmaciones ni invitaciones durante {} min", wait.toMinutes());
            return false;
        }).orElse(true);
    }
}
