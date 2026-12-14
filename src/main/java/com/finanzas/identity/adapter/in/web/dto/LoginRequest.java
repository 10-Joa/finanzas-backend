package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Cuerpo de POST /auth/login. */
public record LoginRequest(@NotBlank String email, @NotBlank String password) {
}
