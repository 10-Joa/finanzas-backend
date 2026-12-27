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
    /** Con esto se reconoce algo, y las cuentas dicen en qué moneda están sus montos. */
    private static final List<String> NAMES = List.of("name", "description");
    private static final List<String> ACCOUNTS = List.of("accountId", "cardAccountId");
    /** Lo que no tiene nombre (un movimiento, un aporte, un límite) se reconoce por esto. */
    private static final List<String> NAMELESS = List.of("note", "type", "date", "amount", "toAccountId", "categoryId", "goalId",
            "month", "from", "to");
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

    /**
     * Como {@link #between} al editar y, si algo cambió, también lo que dice de cuál se trata aunque siga igual, con
     * {@code before} y {@code after} iguales. Sin eso, «el monto pasó de 30 a 35» no dice de qué movimiento.
     */
    public static Map<String, Object> identified(Record before, Record after) {
        Map<String, Object> changes = between(before, after);
        if (changes.isEmpty()) {
            return changes;
        }
        Map<String, Object> now = values(after);
        List<String> identity = new ArrayList<>(NAMES);
        identity.addAll(ACCOUNTS);
        if (NAMES.stream().noneMatch(now::containsKey)) {
            identity.addAll(NAMELESS);
        }
        for (String field : identity) {
            Object value = now.get(field);
            if (value != null && !changes.containsKey(field)) {
                changes.put(field, Map.of("before", value, "after", value));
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
