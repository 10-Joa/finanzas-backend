package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Arrays;

/** Colores de la app entre los que elige la persona. Aquí solo va el nombre: los tonos los pone la interfaz. */
public enum AccentColor {
    GREEN, TEAL, BLUE, INDIGO, PURPLE, PINK, TERRACOTTA, GRAPHITE;

    public static AccentColor of(String name) {
        return Arrays.stream(values())
                .filter(color -> color.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new ValidationException("accentColor", "Elige uno de los colores disponibles"));
    }
}
