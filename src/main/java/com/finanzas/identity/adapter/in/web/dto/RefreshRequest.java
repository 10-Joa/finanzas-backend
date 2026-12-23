package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /auth/refresh y POST /auth/logout. */
public record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {
}
