package com.finanzas.shared.domain;

/** Conflicto con el estado actual (duplicado o versión desactualizada) (HTTP 409). */
public class ConflictException extends DomainException {

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
