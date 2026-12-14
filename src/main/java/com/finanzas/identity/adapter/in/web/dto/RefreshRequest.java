package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Cuerpo de POST /auth/refresh y POST /auth/logout. */
public record RefreshRequest(@NotBlank String refreshToken) {
}
