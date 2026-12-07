package com.finanzas.shared.domain;

/** Base de los errores de negocio. El borde web los traduce a ProblemDetail (RFC 7807). */
public abstract class DomainException extends RuntimeException {

    private final String code;

    protected DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
