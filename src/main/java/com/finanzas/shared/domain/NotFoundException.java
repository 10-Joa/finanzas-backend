package com.finanzas.shared.domain;

/** El recurso pedido no existe en el espacio actual (HTTP 404). */
public class NotFoundException extends DomainException {

    public NotFoundException(String what) {
        super("NOT_FOUND", what + " no existe");
    }

    public NotFoundException(String code, String message) {
        super(code, message);
    }
}
