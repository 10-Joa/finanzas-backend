package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

/**
 * Posición de una página de movimientos: el último elemento entregado (fecha, creación e id), que es el orden de la lista.
 * Viaja como texto opaco (Base64 URL). No lleva firma a propósito: solo mueve la posición dentro de los datos que la
 * persona ya puede ver (el espacio y los filtros se aplican siempre), así que manipularlo no revela nada.
 */
public record TransactionCursor(LocalDate date, Instant createdAt, UUID id) {

    private static final String VERSION = "v1";

    public TransactionCursor {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(id, "id");
    }

    public static TransactionCursor of(Transaction last) {
        return new TransactionCursor(last.date(), last.createdAt(), last.id());
    }

    public String encode() {
        String raw = VERSION + "|" + date + "|" + createdAt + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Un cursor que no se puede leer es un error de validación del parámetro {@code cursor}. */
    public static TransactionCursor decode(String text) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(text.strip()), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 4 || !VERSION.equals(parts[0])) {
                throw new IllegalArgumentException("formato");
            }
            return new TransactionCursor(LocalDate.parse(parts[1]), Instant.parse(parts[2]), UUID.fromString(parts[3]));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new ValidationException("cursor", "El cursor no es válido: usa el nextCursor de la respuesta anterior, tal cual");
        }
    }
}
