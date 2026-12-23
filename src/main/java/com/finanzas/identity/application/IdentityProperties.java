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
        Duration resetTokenTtl,
        boolean emailVerification,
        Duration verificationTokenTtl,
        String defaultBaseCurrency,
        String defaultTimezone,
        int maxLoginAttempts,
        Duration lockDuration,
        int maxSessions,
        String frontendUrl) {
}
