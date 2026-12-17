package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de /invitations/preview, /accept y /decline: el token del enlace. */
public record InvitationTokenRequest(@NotBlank @Size(max = 200) String token) {
}
