package com.finanzas.shared.domain;

import java.util.Locale;

/** Los idiomas de la app. En la base se guarda con su región ({@code users.locale}). */
public enum Language {

    SPANISH("es-PE"), ENGLISH("en-US");

    private final String locale;

    Language(String locale) {
        this.locale = locale;
    }

    public String locale() {
        return locale;
    }

    /** {@code en}, {@code en-GB}… es inglés; todo lo demás, español. */
    public static Language of(String tag) {
        return tag != null && tag.strip().toLowerCase(Locale.ROOT).matches("en(-.*)?") ? ENGLISH : SPANISH;
    }

    /** El que elige la persona: {@code es} o {@code en}. */
    public static Language parse(String code) {
        return switch (code == null ? "" : code.strip().toLowerCase(Locale.ROOT)) {
            case "es" -> SPANISH;
            case "en" -> ENGLISH;
            default -> throw new ValidationException("language", "El idioma debe ser es o en");
        };
    }

    /** Para lo que se escribe en los datos de la persona, como el nombre de una categoría. Los errores van en {@code i18n/en.txt}. */
    public <T> T pick(T spanish, T english) {
        return this == ENGLISH ? english : spanish;
    }
}
