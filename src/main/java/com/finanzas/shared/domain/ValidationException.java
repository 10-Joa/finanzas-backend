package com.finanzas.shared.domain;

/** Un dato de entrada es inválido (HTTP 400, código VALIDATION_ERROR). Indica el campo afectado. */
public class ValidationException extends DomainException {

    private final String field;

    public ValidationException(String field, String message) {
        super("VALIDATION_ERROR", message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
