package com.finanzas.identity.domain;

/** Para qué sirve hoy la sesión de un access token. */
public enum SessionStatus {
    /** Se cerró, se renovó o venció. */
    CLOSED,
    OPEN,
    /** La persona pidió eliminar su cuenta: solo puede recuperarla o dejar listo lo que queda. */
    LEAVING
}
