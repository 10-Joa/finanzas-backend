package com.finanzas.audit.domain;

import java.util.Base64;
import com.finanzas.shared.domain.ValidationException;
import java.nio.charset.StandardCharsets;

/** Posición en el historial: el id de la última entrada entregada. Viaja como texto opaco, igual que el de los movimientos. */
public record AuditCursor(long id) {

    private static final String VERSION = "a1|";

    public String encode() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((VERSION + id).getBytes(StandardCharsets.UTF_8));
    }

    public static AuditCursor decode(String text) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(text.strip()), StandardCharsets.UTF_8);
            if (!raw.startsWith(VERSION)) {
                throw new IllegalArgumentException("formato");
            }
            return new AuditCursor(Long.parseLong(raw.substring(VERSION.length())));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("cursor", "El cursor no es válido: usa el nextCursor de la respuesta anterior, tal cual");
        }
    }
}
