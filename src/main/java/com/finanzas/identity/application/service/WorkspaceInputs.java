package com.finanzas.identity.application.service;

import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.ModuleName;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.shared.domain.ValidationException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Convierte el texto que llega de la API en tipos del dominio. Todos los métodos devuelven null cuando el valor es null
 * (en un cambio de ajustes significa «no tocar»); un texto inválido lanza ValidationException indicando el campo.
 */
final class WorkspaceInputs {

    private WorkspaceInputs() {
    }

    static String required(String value, String field, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, message);
        }
        return value;
    }

    static Currency currency(String code) {
        if (code == null) {
            return null;
        }
        try {
            return Currency.getInstance(code.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("baseCurrency", "La moneda no es válida (use un código ISO 4217 como PEN o USD)");
        }
    }

    static ZoneId zone(String id) {
        if (id == null) {
            return null;
        }
        String value = id.strip();
        if (!ZoneId.getAvailableZoneIds().contains(value)) {
            throw new ValidationException("timezone", "La zona horaria no es válida (por ejemplo America/Lima)");
        }
        return ZoneId.of(value);
    }

    static WeekStart weekStart(String value) {
        return enumValue(WeekStart.class, value, "weekStartsOn", "El inicio de semana debe ser MONDAY o SUNDAY");
    }

    static CardAccountingMode cardMode(String value) {
        return enumValue(CardAccountingMode.class, value, "cardAccountingMode",
                "El criterio de tarjetas debe ser ON_PAYMENT u ON_PURCHASE");
    }

    static Set<ModuleName> modules(List<String> values) {
        if (values == null) {
            return null;
        }
        EnumSet<ModuleName> modules = EnumSet.noneOf(ModuleName.class);
        for (String value : values) {
            modules.add(enumValue(ModuleName.class, value, "enabledModules",
                    "Cada módulo debe ser INSTALLMENTS, SAVINGS, PROJECTS o REPORTS"));
        }
        return modules;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value, String field, String message) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, message);
        }
    }
}
