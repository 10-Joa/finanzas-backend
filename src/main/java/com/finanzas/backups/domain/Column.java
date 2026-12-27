package com.finanzas.backups.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Una columna de la copia y lo que se acepta en ella. El archivo pudo editarse: aquí se rechaza lo que la base admitiría
 * pero dejaría el espacio inservible o sería peligroso; las demás reglas las comprueban sus restricciones.
 */
record Column(String name, Kind kind) {

    enum Kind { ID, TEXT, NAME, URL, CURRENCY, NUMBER, BOOLEAN, DATE, INSTANT, KEY, PHOTO }

    private static final int MAX_TEXT = 2000;
    private static final int MAX_YEAR = 2999;
    /** Las claves que pone el servidor: dicen qué meses generó ya un fijo y qué interés va con qué pago. */
    private static final Pattern SERVER_KEY = Pattern.compile("(rule:|installment-[a-z]+:)([0-9a-f-]{36})(:\\d{4}-\\d{2})?");

    /** El valor listo para guardar; null si no debe guardarse. {@code newId}: el id que toma cada uno en el espacio nuevo. */
    Object accept(Object value, UnaryOperator<UUID> newId) {
        if (value == null) {
            return null;
        }
        return switch (kind) {
            case ID -> newId.apply(uuid(text(value))).toString();
            case TEXT -> limited(value);
            case NAME -> require(limited(value), !limited(value).isBlank());
            case URL -> require(limited(value), isWeb(limited(value)));
            case CURRENCY -> currency(text(value));
            case NUMBER -> require(value, value instanceof Number);   // como texto, PostgreSQL aceptaría «NaN»
            case BOOLEAN -> require(value, value instanceof Boolean);
            case DATE -> date(text(value));
            case INSTANT -> instant(text(value));
            case KEY -> key(limited(value), newId);
            case PHOTO -> text(value);
        };
    }

    private String key(String value, UnaryOperator<UUID> newId) {
        Matcher server = SERVER_KEY.matcher(value);
        return server.matches()
                ? server.group(1) + newId.apply(uuid(server.group(2))) + (server.group(3) == null ? "" : server.group(3))
                : null;   // la de un cliente solo servía para no repetir una petición
    }

    private String text(Object value) {
        return (String) require(value, value instanceof String);
    }

    private String limited(Object value) {
        String text = text(value);
        return require(text, text.length() <= MAX_TEXT);
    }

    private UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private String currency(String value) {
        try {
            return Currency.getInstance(value).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    /** Como texto, PostgreSQL aceptaría «infinity». */
    private String date(String value) {
        try {
            int year = LocalDate.parse(value).getYear();
            return require(value, year >= 1 && year <= MAX_YEAR);
        } catch (DateTimeException e) {
            throw invalid();
        }
    }

    private String instant(String value) {
        try {
            int year = OffsetDateTime.parse(value).getYear();
            return require(value, year >= 1 && year <= MAX_YEAR);
        } catch (DateTimeException e) {
            throw invalid();
        }
    }

    /** La web lo abre: solo http y https. */
    private static boolean isWeb(String value) {
        try {
            URI uri = new URI(value);
            return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private <T> T require(T value, boolean valid) {
        if (!valid) {
            throw invalid();
        }
        return value;
    }

    private BusinessRuleException invalid() {
        return Backup.invalid("tiene un dato que no es válido (" + name + ")");
    }
}
