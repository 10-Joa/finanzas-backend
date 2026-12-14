package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;

/** Token de un solo uso para definir una contraseña nueva. Se guarda solo su hash. */
public record PasswordResetToken(UUID id, UserId userId, String tokenHash, Instant expiresAt, Instant usedAt) {

    public boolean isUsable(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }
}
