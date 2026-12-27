package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /auth/register. Los tres últimos son opcionales. */
public record RegisterRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @Size(max = 64) String timezone,
        @Size(max = 3) String baseCurrency,
        Boolean createWorkspace) {
}
