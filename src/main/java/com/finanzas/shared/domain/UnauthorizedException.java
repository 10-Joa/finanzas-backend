package com.finanzas.shared.domain;

/** Falta autenticación o es inválida (HTTP 401). */
public class UnauthorizedException extends DomainException {

    public UnauthorizedException(String code, String message) {
        super(code, message);
    }
}
