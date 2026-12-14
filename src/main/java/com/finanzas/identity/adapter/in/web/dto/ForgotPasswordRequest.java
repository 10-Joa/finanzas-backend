package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Cuerpo de POST /auth/forgot-password. */
public record ForgotPasswordRequest(@NotBlank String email) {
}
