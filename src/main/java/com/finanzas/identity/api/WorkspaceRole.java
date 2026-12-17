package com.finanzas.identity.api;

/**
 * Rol de la persona en el espacio activo, tal como lo ven los demás módulos. El orden es la jerarquía:
 * OWNER administra, EDITOR registra y edita, VIEWER solo consulta.
 */
public enum WorkspaceRole {
    OWNER, EDITOR, VIEWER;

    /** ¿Este rol alcanza para una acción que exige al menos {@code minimum}? */
    public boolean allows(WorkspaceRole minimum) {
        return ordinal() <= minimum.ordinal();
    }
}
