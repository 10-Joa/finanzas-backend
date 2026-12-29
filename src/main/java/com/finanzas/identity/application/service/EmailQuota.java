package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.UsageStore;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Correos al día, entre todas las personas, de lo que cualquiera puede provocar: confirmaciones e invitaciones. Queda por
 * debajo de lo que admite el proveedor para que nadie deje sin envíos a la recuperación de contraseña, que tiene otro cupo.
 * Una parte se guarda para los avisos sin los que alguien perdería sus datos: su cuenta se va a eliminar, o quien iba a
 * quedarse con su espacio ya no puede.
 */
@Component
class EmailQuota {

    private static final Logger log = LoggerFactory.getLogger(EmailQuota.class);

    private static final int RESERVED_PART = 7;

    /** Recuperaciones al día, entre todos. Alto, o serviría para dejar a los demás sin ellas; con lo anterior cabe en el tope del proveedor. */
    static final int MAX_RECOVERIES = 150;

    private final RequestLimiter recoveries;
    private final RequestLimiter limiter;
    private final RequestLimiter reserved;

    EmailQuota(IdentityProperties properties, Clock clock, UsageStore store) {
        int kept = properties.dailyEmails() / RESERVED_PART;
        this.limiter = RequestLimiter.remembered(store, "correos", clock, properties.dailyEmails() - kept, Duration.ofDays(1));
        this.reserved = RequestLimiter.remembered(store, "correos-reservados", clock, kept, Duration.ofDays(1));
        this.recoveries = RequestLimiter.remembered(store, "recuperaciones", clock, MAX_RECOVERIES, Duration.ofDays(1));
    }

    /** Para un aviso que evita perder datos: si el cupo de todos se agotó, usa el reservado. */
    boolean tryUseReserved() {
        return tryUse() || reserved.use("avisos").isEmpty();
    }

    /** La recuperación de contraseña tiene su propio cupo: ni gasta el de los demás ni se queda sin él. */
    boolean tryUseRecovery() {
        return recoveries.use("todos").map(wait -> {
            log.error("Cupo diario de recuperaciones agotado durante {} min: alguien puede estar abusando", wait.toMinutes());
            return false;
        }).orElse(true);
    }

    /** Anota un envío; {@code false} si hoy ya no caben más. */
    boolean tryUse() {
        return limiter.use("todos").map(wait -> {
            log.warn("Cupo diario de correos agotado: no salen confirmaciones ni invitaciones durante {} min", wait.toMinutes());
            return false;
        }).orElse(true);
    }
}
