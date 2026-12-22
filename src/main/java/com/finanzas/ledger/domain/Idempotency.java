package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Objects;

/** Clave de idempotencia de un registro y la huella de su cuerpo: sirve para reconocer un reintento (misma clave, mismo cuerpo). */
public record Idempotency(String key, String requestHash) {

    public static final int MAX_KEY_LENGTH = 100;

    public Idempotency {
        Objects.requireNonNull(requestHash, "requestHash");
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("La clave de idempotencia no puede estar vacía");
        }
    }

    /** Interpreta la cabecera Idempotency-Key: vacía = sin clave (null); más de 100 caracteres = error de validación. */
    public static String cleanKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String key = header.strip();
        if (key.length() > MAX_KEY_LENGTH) {
            throw new ValidationException("Idempotency-Key", "La clave admite hasta " + MAX_KEY_LENGTH + " caracteres");
        }
        return key;
    }

    /** ¿El reintento trae el mismo cuerpo que el original? */
    public boolean sameRequest(Idempotency other) {
        return other != null && requestHash.equals(other.requestHash);
    }
}
