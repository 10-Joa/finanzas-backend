package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /auth/forgot-password. */
public record ForgotPasswordRequest(@NotBlank @Size(max = 254) String email) {
}
