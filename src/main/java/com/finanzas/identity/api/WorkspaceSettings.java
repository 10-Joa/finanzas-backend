package com.finanzas.identity.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Objects;

/**
 * Los ajustes del espacio que otros módulos necesitan: la moneda base (en la que se reportan los montos), la zona
 * horaria (para saber qué es «hoy»), el día en que empieza la semana y el criterio de tarjetas de los reportes.
 */
public record WorkspaceSettings(WorkspaceId workspaceId, Currency baseCurrency, ZoneId timezone, DayOfWeek weekStartsOn,
                                CardCriterion cardCriterion) {

    public WorkspaceSettings {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(baseCurrency, "baseCurrency");
        Objects.requireNonNull(timezone, "timezone");
        Objects.requireNonNull(weekStartsOn, "weekStartsOn");
        Objects.requireNonNull(cardCriterion, "cardCriterion");
    }
}
