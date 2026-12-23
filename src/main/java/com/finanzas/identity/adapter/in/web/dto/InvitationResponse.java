package com.finanzas.identity.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Los campos sin valor (aceptada, revocada, enlace) no aparecen. El enlace y si salió el correo solo vienen al crearla. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record InvitationResponse(UUID id, String email, String role, Instant expiresAt, Instant acceptedAt,
                                 Instant revokedAt, String link, Boolean emailSent) {
}
