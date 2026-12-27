package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;

/** Persona que pertenece a un espacio, con su rol (vista de lectura que une la membresía con los datos del usuario). {@code leaving}: pidió eliminar su cuenta. */
public record Member(UserId userId, String name, EmailAddress email, Role role, boolean leaving) {

    public boolean isOwner() {
        return role == Role.OWNER;
    }

    public Member withRole(Role newRole) {
        return new Member(userId, name, email, newRole, leaving);
    }
}
