package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Instant;
import java.util.UUID;

/** Persona con cuenta en el sistema. La contraseña se guarda solo como hash. */
public record User(UserId id, EmailAddress email, String passwordHash, String name, String locale, Instant disabledAt,
                   Instant emailVerifiedAt) {

    public static User register(EmailAddress email, String passwordHash, String name) {
        return new User(new UserId(UUID.randomUUID()), email, passwordHash, cleanName(name), "es-PE", null, null);
    }

    public User renamed(String newName) {
        return new User(id, email, passwordHash, cleanName(newName), locale, disabledAt, emailVerifiedAt);
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > 120) {
            throw new ValidationException("name", "El nombre admite hasta 120 caracteres");
        }
        return clean;
    }

    public User withEmailVerified(Instant at) {
        return new User(id, email, passwordHash, name, locale, disabledAt, at);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /** Lo que relaciona a esta persona con otras exige saber que el correo es suyo. Sus propias finanzas, no. */
    public void requireVerifiedEmail() {
        if (!isEmailVerified()) {
            throw new ForbiddenException("EMAIL_NOT_VERIFIED", "Confirma tu correo para invitar o ver y aceptar invitaciones");
        }
    }

    public boolean isEnabled() {
        return disabledAt == null;
    }
}
