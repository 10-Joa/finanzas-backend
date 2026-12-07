package com.finanzas.shared.domain;

/** El usuario no tiene permiso para esta acción o este espacio (HTTP 403). */
public class ForbiddenException extends DomainException {

    public ForbiddenException(String code, String message) {
        super(code, message);
    }
}
