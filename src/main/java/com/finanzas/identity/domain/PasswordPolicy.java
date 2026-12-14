package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ValidationException;
import java.nio.charset.StandardCharsets;

/** Regla de contraseñas: de 8 caracteres a 72 bytes (72 es el límite del algoritmo de hash). */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password, String field) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new ValidationException(field, "La contraseña debe tener al menos " + MIN_LENGTH + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new ValidationException(field, "La contraseña admite hasta " + MAX_BYTES + " caracteres");
        }
    }
}
