package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Cuerpo de POST /workspaces. Los valores de moneda, zona y enumerados los valida el caso de uso (VALIDATION_ERROR con el campo). */
public record WorkspaceCreateRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 3) String baseCurrency,
        @NotBlank @Size(max = 64) String timezone,
        @Size(max = 10) String weekStartsOn,
        @Size(max = 20) String cardAccountingMode,
        @Size(max = 10) List<@Size(max = 20) String> enabledModules) {
}
