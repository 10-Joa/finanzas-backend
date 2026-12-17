package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo de PUT /workspaces/{id}/members/{userId}/role. Solo EDITOR o VIEWER (lo valida el caso de uso). */
public record RoleUpdateRequest(@NotBlank @Size(max = 10) String role) {
}
