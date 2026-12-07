package com.finanzas.shared.domain;

/** Una regla de negocio no se cumple (HTTP 422). */
public class BusinessRuleException extends DomainException {

    public BusinessRuleException(String code, String message) {
        super(code, message);
    }
}
