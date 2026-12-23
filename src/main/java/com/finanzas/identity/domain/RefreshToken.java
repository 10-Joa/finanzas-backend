package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;

/**
 * Token de renovación de sesión. Se guarda solo su hash. Cada uso lo anula y entrega uno nuevo (rotación), que conserva
 * cuándo se inició la sesión. {@code device} es el navegador o la app que la usa; puede ser null.
 */
public record RefreshToken(UUID id, UserId userId, String tokenHash, Instant expiresAt, Instant revokedAt, UUID replacedBy,
                           Instant sessionStartedAt, String device) {

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Si fue reemplazado por otro, un nuevo uso suyo indica que alguien lo copió. */
    public boolean wasRotated() {
        return replacedBy != null;
    }
}
