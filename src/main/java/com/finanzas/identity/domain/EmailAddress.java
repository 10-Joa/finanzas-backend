package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Correo electrónico normalizado (sin espacios y en minúsculas). Dos correos que solo difieren en mayúsculas son el mismo. */
public record EmailAddress(String value) {

    private static final Pattern PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public EmailAddress {
        if (value == null || value.isBlank()) {
            throw new ValidationException("email", "El correo es obligatorio");
        }
        value = value.strip().toLowerCase(Locale.ROOT);
        if (value.length() > 254 || !PATTERN.matcher(value).matches()) {
            throw new ValidationException("email", "El correo no es válido");
        }
    }
}
