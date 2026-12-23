package com.finanzas.imports.domain;

import java.text.Normalizer;
import java.util.Locale;

/** Comparación de textos escritos a mano. */
public final class Texts {

    private Texts() {
    }

    /** Sin mayúsculas, tildes ni espacios de más. */
    public static String key(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").strip()
                .replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
