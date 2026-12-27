package com.finanzas.identity.domain;

import java.time.Instant;

/** Cuándo se borra un espacio para todos, y por qué. */
public record SpaceDeletion(Instant at, Reason reason) {

    public enum Reason {
        /** Su dueño eliminó el espacio. */
        SPACE,
        /** Su dueño eliminó su cuenta y eligió borrarlo. */
        ACCOUNT,
        /** Su dueño eliminó su cuenta y la persona a la que se lo iba a pasar ya no es miembro, o también elimina la suya. */
        NEW_OWNER_LEFT,
        /** Su dueño eliminó su cuenta e invitó a alguien de fuera a quedárselo, que aún no acepta. */
        NEW_OWNER_PENDING
    }
}
