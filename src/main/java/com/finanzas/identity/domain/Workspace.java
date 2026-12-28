package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Espacio: conjunto independiente de datos, moneda y miembros. Es inmutable: cambiar ajustes devuelve otro espacio.
 * {@code deletion}: null si no se va a borrar.
 */
public record Workspace(WorkspaceId id, String name, Currency baseCurrency, ZoneId timezone, WeekStart weekStartsOn,
                        CardAccountingMode cardAccountingMode, Set<ModuleName> enabledModules, SpaceDeletion deletion) {

    public static final int MAX_NAME_LENGTH = 120;
    /** Espacios propios por persona, contando los que están por eliminarse: siguen ocupando sitio. */
    public static final int MAX_OWNED = 20;

    public Workspace {
        EnumSet<ModuleName> copy = EnumSet.noneOf(ModuleName.class);
        copy.addAll(enabledModules);
        enabledModules = Collections.unmodifiableSet(copy);
    }

    /** El espacio propio que recibe cada persona al registrarse. */
    public static Workspace createPersonal(String name, Currency baseCurrency, ZoneId timezone) {
        return new Workspace(new WorkspaceId(UUID.randomUUID()), name, baseCurrency, timezone, WeekStart.MONDAY,
                CardAccountingMode.ON_PAYMENT, EnumSet.allOf(ModuleName.class), null);
    }

    /** Un espacio nuevo creado por una persona. Lo que no se indica (null) toma el valor por defecto. */
    public static Workspace create(String name, Currency baseCurrency, ZoneId timezone, WeekStart weekStartsOn,
                                   CardAccountingMode cardAccountingMode, Set<ModuleName> enabledModules) {
        return new Workspace(new WorkspaceId(UUID.randomUUID()), cleanName(name), baseCurrency, timezone,
                weekStartsOn == null ? WeekStart.MONDAY : weekStartsOn,
                cardAccountingMode == null ? CardAccountingMode.ON_PAYMENT : cardAccountingMode,
                enabledModules == null ? EnumSet.allOf(ModuleName.class) : enabledModules, null);
    }

    /**
     * Aplica solo los ajustes enviados (los null se conservan). Cambiar la moneda base no recalcula nada: los
     * equivalentes ya guardados son una foto del momento. Cambiar el criterio de tarjetas solo afecta los reportes.
     */
    public Workspace withSettings(String newName, Currency newCurrency, ZoneId newTimezone, WeekStart newWeekStart,
                                  CardAccountingMode newMode, Set<ModuleName> newModules) {
        return new Workspace(id,
                newName == null ? name : cleanName(newName),
                newCurrency == null ? baseCurrency : newCurrency,
                newTimezone == null ? timezone : newTimezone,
                newWeekStart == null ? weekStartsOn : newWeekStart,
                newMode == null ? cardAccountingMode : newMode,
                newModules == null ? enabledModules : newModules, deletion);
    }

    /** Su dueño lo eliminó a propósito, sin eliminar su cuenta. */
    public boolean isBeingDeleted() {
        return deletion != null && deletion.reason() == SpaceDeletion.Reason.SPACE;
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre del espacio es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("name", "El nombre admite hasta " + MAX_NAME_LENGTH + " caracteres");
        }
        return clean;
    }
}
