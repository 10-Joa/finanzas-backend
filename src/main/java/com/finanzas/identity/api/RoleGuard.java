package com.finanzas.identity.api;

import com.finanzas.shared.domain.ForbiddenException;

/**
 * Guardia de roles reutilizable: cada caso de uso declara el rol mínimo que exige
 * (VIEWER lee, EDITOR escribe, OWNER administra). Si no alcanza, responde 403 {@code ROLE_INSUFFICIENT}.
 * Ejemplo: {@code RoleGuard.require(access, WorkspaceRole.EDITOR);}
 */
public final class RoleGuard {

    private RoleGuard() {
    }

    /** Devuelve el mismo acceso si el rol alcanza, para poder encadenarlo; si no, lanza {@link ForbiddenException}. */
    public static WorkspaceAccess require(WorkspaceAccess access, WorkspaceRole minimum) {
        if (!access.can(minimum)) {
            throw new ForbiddenException("ROLE_INSUFFICIENT", "Tu rol no permite esta acción");
        }
        return access;
    }
}
