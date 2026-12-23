package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.UUID;

/** Token de un solo uso para confirmar el correo de una cuenta. Se guarda solo su hash. */
public record EmailVerificationToken(UUID id, UserId userId, String tokenHash, Instant expiresAt) {
}
