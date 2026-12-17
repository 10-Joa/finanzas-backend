package com.finanzas.identity.adapter.in.web.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

/** Cuerpo de PUT /workspaces/{id}/settings: todo opcional, solo se cambia lo que llega. */
public record WorkspaceSettingsRequest(
        @Size(max = 120) String name,
        @Size(max = 3) String baseCurrency,
        @Size(max = 64) String timezone,
        @Size(max = 10) String weekStartsOn,
        @Size(max = 20) String cardAccountingMode,
        @Size(max = 10) List<@Size(max = 20) String> enabledModules) {
}
