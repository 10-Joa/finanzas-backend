package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST /workspaces/{id}/deletion y /workspaces/{id}/leave. */
public record PasswordRequest(@NotBlank @Size(max = 200) String password) {
}
