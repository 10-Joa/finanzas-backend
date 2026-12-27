package com.finanzas.identity.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuración del módulo de identidad (prefijo app.identity en application.yaml). */
@ConfigurationProperties(prefix = "app.identity")
public record IdentityProperties(
        String jwtPrivateKeyLocation,
        String jwtPublicKeyLocation,
        boolean jwtGenerateKeysIfMissing,
        String jwtIssuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Duration refreshGrace,
        Duration resetTokenTtl,
        boolean emailVerification,
        Duration verificationTokenTtl,
        String defaultBaseCurrency,
        String defaultTimezone,
        int maxLoginAttempts,
        Duration lockDuration,
        int maxSessions,
        int dailyEmails,
        Duration deletionGrace,
        String frontendUrl) {

    /** Un valor mal escrito detiene el arranque, en vez de crear enlaces que nacen vencidos. */
    public IdentityProperties {
        for (Duration duration : new Duration[] {accessTokenTtl, refreshTokenTtl, refreshGrace, resetTokenTtl,
                verificationTokenTtl, lockDuration, deletionGrace}) {
            if (duration == null || duration.compareTo(Duration.ofMinutes(1)) < 0) {
                throw new IllegalArgumentException("app.identity: las duraciones deben ser de un minuto o más, y una es " + duration);
            }
        }
        if (maxLoginAttempts < 1 || maxSessions < 1 || dailyEmails < 1) {
            throw new IllegalArgumentException("app.identity: max-login-attempts, max-sessions y daily-emails deben ser 1 o más");
        }
    }
}
