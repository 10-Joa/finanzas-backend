package com.finanzas.identity.application.port.in;

/** Resultado de abrir una sesión: el usuario y su par de tokens. */
public record AuthSession(UserView user, String accessToken, String refreshToken, long expiresInSeconds) {
}
