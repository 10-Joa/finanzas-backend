package com.finanzas.imports.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Las columnas que se entienden. Se reconocen por la cabecera, en español (como las escribe {@code GET /reports/export.csv}) o
 * en inglés, en cualquier orden y sin distinguir mayúsculas ni tildes. Las demás columnas se ignoran.
 */
public enum ImportColumn {
    DATE("date", "fecha"),
    TYPE("type", "tipo"),
    STATUS("status", "estado"),
    AMOUNT("amount", "monto", "importe"),
    CURRENCY("currency", "moneda"),
    ACCOUNT("account", "cuenta"),
    CATEGORY("category", "categoria"),
    NOTE("note", "nota", "descripcion", "description"),
    TO_ACCOUNT("toAccount", "cuenta destino", "to account"),
    TO_AMOUNT("toAmount", "monto destino", "to amount"),
    EXCHANGE_RATE("exchangeRate", "tipo de cambio", "exchange rate");

    private static final Set<ImportColumn> REQUIRED = Set.of(DATE, AMOUNT, ACCOUNT);

    private final String key;
    private final Set<String> names;

    ImportColumn(String key, String... aliases) {
        this.key = key;
        Set<String> all = new HashSet<>(Set.of(aliases));
        all.add(Texts.key(key));
        this.names = Set.copyOf(all);
    }

    /** El nombre con el que la fila guarda este dato. */
    public String key() {
        return key;
    }

    /** Qué columna hay en cada posición de la cabecera. */
    public static Map<Integer, ImportColumn> locate(List<String> header) {
        Map<Integer, ImportColumn> found = new LinkedHashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String name = Texts.key(header.get(i));
            for (ImportColumn column : values()) {
                if (column.names.contains(name)) {
                    if (found.containsValue(column)) {
                        throw new ValidationException("file", "La columna «" + header.get(i).strip() + "» está repetida");
                    }
                    found.put(i, column);
                }
            }
        }
        List<String> missing = REQUIRED.stream().filter(c -> !found.containsValue(c)).sorted().map(c -> "«" + c.spanish() + "»").toList();
        if (!missing.isEmpty()) {
            throw new ValidationException("file", "La primera fila debe tener los nombres de las columnas; falta "
                    + String.join(", ", missing));
        }
        return found;
    }

    private String spanish() {
        return switch (this) {
            case DATE -> "fecha";
            case AMOUNT -> "monto";
            default -> "cuenta";
        };
    }
}
