package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.User;

/** Emite el token de acceso (JWT) de un usuario. */
public interface TokenIssuer {

    AccessToken issue(User user);

    record AccessToken(String value, long expiresInSeconds) {
    }
}
