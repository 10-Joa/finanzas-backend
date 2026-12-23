package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /auth/verify-email. El token viaja en el cuerpo, nunca en la ruta. */
public record VerifyEmailRequest(@NotBlank @Size(max = 200) String token) {
}
