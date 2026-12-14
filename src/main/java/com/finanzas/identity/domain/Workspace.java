package com.finanzas.identity.domain;

import com.finanzas.shared.domain.WorkspaceId;
import java.time.ZoneId;
import java.util.Currency;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Espacio: conjunto independiente de datos, moneda y miembros. */
public record Workspace(WorkspaceId id, String name, Currency baseCurrency, ZoneId timezone, WeekStart weekStartsOn,
                        CardAccountingMode cardAccountingMode, Set<ModuleName> enabledModules) {

    /** El espacio propio que recibe cada persona al registrarse. */
    public static Workspace createPersonal(String name, Currency baseCurrency, ZoneId timezone) {
        return new Workspace(new WorkspaceId(UUID.randomUUID()), name, baseCurrency, timezone, WeekStart.MONDAY,
                CardAccountingMode.ON_PAYMENT, EnumSet.allOf(ModuleName.class));
    }
}
