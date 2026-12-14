package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.User;
import java.util.UUID;

/** Emite el token de acceso (JWT) de un usuario, ligado a una sesión (el refresh token con el que nació). */
public interface TokenIssuer {

    AccessToken issue(User user, UUID sessionId);

    record AccessToken(String value, long expiresInSeconds) {
    }
}
