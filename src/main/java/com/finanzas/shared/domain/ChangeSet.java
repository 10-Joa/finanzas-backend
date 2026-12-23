package com.finanzas.shared.domain;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Qué campos cambian entre dos versiones de un objeto del dominio (un record): {@code {name: {before, after}}}. Al crear
 * solo hay {@code after} y al borrar solo {@code before}. Omite los campos técnicos y los que por su nombre podrían llevar
 * un secreto; los campos que no son un valor simple (listas de cuotas, contenido de archivos) tampoco se copian.
 */
public final class ChangeSet {

    private static final Set<String> TECHNICAL = Set.of("id", "workspaceId", "version", "createdBy", "createdAt", "updatedAt",
            "idempotency");
    private static final List<String> SECRET = List.of("password", "token", "hash", "secret", "key");
    private static final Object NOT_SIMPLE = new Object();

    private ChangeSet() {
    }

    /** Uno de los dos puede ser null (creación o borrado). */
    public static Map<String, Object> between(Record before, Record after) {
        Map<String, Object> old = before == null ? Map.of() : values(before);
        Map<String, Object> now = after == null ? Map.of() : values(after);
        Map<String, Object> changes = new LinkedHashMap<>();
        Set<String> fields = new LinkedHashSet<>(old.keySet());
        fields.addAll(now.keySet());
        for (String field : fields) {
            Object a = old.get(field);
            Object b = now.get(field);
            if (!same(a, b)) {
                Map<String, Object> change = new LinkedHashMap<>();
                if (a != null) {
                    change.put("before", a);
                }
                if (b != null) {
                    change.put("after", b);
                }
                changes.put(field, change);
            }
        }
        return changes;
    }

    private static boolean same(Object a, Object b) {
        return a instanceof BigDecimal x && b instanceof BigDecimal y ? x.compareTo(y) == 0 : Objects.equals(a, b);
    }

    private static Map<String, Object> values(Record source) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (RecordComponent component : source.getClass().getRecordComponents()) {
            String name = component.getName();
            String lower = name.toLowerCase(Locale.ROOT);
            if (TECHNICAL.contains(name) || SECRET.stream().anyMatch(lower::contains)) {
                continue;
            }
            Object value = simple(read(component, source));
            if (value != null && value != NOT_SIMPLE) {
                values.put(name, value);
            }
        }
        return values;
    }

    private static Object read(RecordComponent component, Record source) {
        try {
            return component.getAccessor().invoke(source);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No se pudo leer " + component.getName(), e);
        }
    }

    private static Object simple(Object value) {
        return switch (value) {
            case null -> null;
            case String s -> s;
            case Boolean b -> b;
            case Number n -> n;
            case Money m -> m.amount();
            case Enum<?> e -> e.name();
            case Currency c -> c.getCurrencyCode();
            case UUID id -> id.toString();
            case Temporal t -> t.toString();
            case ZoneId z -> z.getId();
            case Collection<?> many -> simpleList(many);
            case Record r when r.getClass().getRecordComponents().length == 1 -> simple(read(r.getClass().getRecordComponents()[0], r));
            default -> NOT_SIMPLE;
        };
    }

    private static Object simpleList(Collection<?> many) {
        List<Object> values = new ArrayList<>();
        for (Object item : many) {
            Object value = simple(item);
            if (value == null || value == NOT_SIMPLE) {
                return NOT_SIMPLE;
            }
            values.add(value);
        }
        return values;
    }
}
