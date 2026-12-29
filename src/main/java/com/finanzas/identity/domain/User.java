package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import java.time.Instant;
import java.util.UUID;

/** Persona con cuenta en el sistema. La contraseña se guarda solo como hash. */
public record User(UserId id, EmailAddress email, String passwordHash, String name, String locale, Instant disabledAt,
                   Instant emailVerifiedAt, Instant deletionAt, AccentColor accentColor) {

    public static User register(EmailAddress email, String passwordHash, String name) {
        return new User(new UserId(UUID.randomUUID()), email, passwordHash, cleanName(name), "es-PE", null, null, null,
                AccentColor.GREEN);
    }

    public User renamed(String newName) {
        return new User(id, email, passwordHash, cleanName(newName), locale, disabledAt, emailVerifiedAt, deletionAt, accentColor);
    }

    public Language language() {
        return Language.of(locale);
    }

    public User withLanguage(Language language) {
        return new User(id, email, passwordHash, name, language.locale(), disabledAt, emailVerifiedAt, deletionAt, accentColor);
    }

    public User withAccentColor(AccentColor color) {
        return new User(id, email, passwordHash, name, locale, disabledAt, emailVerifiedAt, deletionAt, color);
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
        return new User(id, email, passwordHash, name, locale, disabledAt, at, deletionAt, accentColor);
    }

    /** {@code at}: cuándo se elimina la cuenta. null: la persona se arrepintió. */
    public User withDeletion(Instant at) {
        return new User(id, email, passwordHash, name, locale, disabledAt, emailVerifiedAt, at, accentColor);
    }

    /** Ya no se puede entrar ni saber de quién era. El id se conserva: lo que hizo en espacios de otros sigue siendo de alguien. */
    public User erased(Instant at) {
        String number = "%08d".formatted(Math.floorMod(id.value().hashCode(), 100_000_000));
        return new User(id, new EmailAddress("eliminado-" + id.value() + "@usuario.invalid"), "{bcrypt}eliminado",
                "Usuario eliminado " + number, locale, at, null, null, accentColor);
    }

    public boolean isDeletionDue(Instant now) {
        return deletionAt != null && isEnabled() && !deletionAt.isAfter(now);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /** Lo que relaciona a esta persona con otras exige saber que el correo es suyo. Sus propias finanzas, no, salvo los archivos. */
    public void requireVerifiedEmail() {
        if (!isEmailVerified()) {
            throw new ForbiddenException("EMAIL_NOT_VERIFIED", "Confirma tu correo para invitar o ver y aceptar invitaciones");
        }
    }

    /** Los archivos son lo que más ocupa: con un correo inventado nadie debe poder llenar el servidor. */
    public void requireVerifiedEmailForFiles() {
        if (!isEmailVerified()) {
            throw new ForbiddenException("EMAIL_NOT_VERIFIED", "Confirma tu correo para subir o descargar archivos");
        }
    }

    public boolean isEnabled() {
        return disabledAt == null;
    }
}
