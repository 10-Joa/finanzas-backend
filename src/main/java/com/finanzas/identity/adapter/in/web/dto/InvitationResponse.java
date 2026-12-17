package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Los campos sin valor (aceptada, revocada, enlace) no aparecen. El enlace solo viene al crear la invitación. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InvitationResponse(UUID id, String email, String role, Instant expiresAt, Instant acceptedAt,
                                 Instant revokedAt, String link) {
}
