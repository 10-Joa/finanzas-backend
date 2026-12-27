package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Cuerpo de POST /workspaces/{id}/transfer. */
public record WorkspaceTransferRequest(@NotBlank @Size(max = 200) String password, @NotNull UUID newOwnerId) {
}
