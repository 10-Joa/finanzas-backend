package com.finanzas.identity.domain;

import com.finanzas.shared.domain.ValidationException;
import java.util.Locale;

/**
 * Rol de una persona en un espacio: dueño (administra), editor (registra y edita) o visualizador (solo consulta).
 * La comprobación de permisos por jerarquía vive en {@code identity.api.WorkspaceRole}/{@code RoleGuard}.
 */
public enum Role {
    OWNER, EDITOR, VIEWER;

    /** Solo EDITOR y VIEWER se pueden asignar o invitar; el dueño es único y nace con el espacio. */
    public boolean isAssignable() {
        return this != OWNER;
    }

    /** Convierte el texto recibido (EDITOR o VIEWER, sin distinguir mayúsculas) o lanza un error de validación del campo. */
    public static Role parseAssignable(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field, "El rol es obligatorio (EDITOR o VIEWER)");
        }
        Role role;
        try {
            role = valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "El rol debe ser EDITOR o VIEWER");
        }
        if (!role.isAssignable()) {
            throw new ValidationException(field, "El rol debe ser EDITOR o VIEWER");
        }
        return role;
    }
}
