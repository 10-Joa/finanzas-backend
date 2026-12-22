package com.finanzas.identity.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Objects;

/** Los ajustes del espacio que otros módulos necesitan: la moneda base (en la que se reportan los montos) y la zona horaria (para saber qué es «hoy»). */
public record WorkspaceSettings(WorkspaceId workspaceId, Currency baseCurrency, ZoneId timezone) {

    public WorkspaceSettings {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(baseCurrency, "baseCurrency");
        Objects.requireNonNull(timezone, "timezone");
    }
}
