package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Instant;
import java.util.UUID;

/** Persona con cuenta en el sistema. La contraseña se guarda solo como hash. */
public record User(UserId id, EmailAddress email, String passwordHash, String name, String locale, Instant disabledAt) {

    public static User register(EmailAddress email, String passwordHash, String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > 120) {
            throw new ValidationException("name", "El nombre admite hasta 120 caracteres");
        }
        return new User(new UserId(UUID.randomUUID()), email, passwordHash, clean, "es-PE", null);
    }

    public boolean isEnabled() {
        return disabledAt == null;
    }
}
