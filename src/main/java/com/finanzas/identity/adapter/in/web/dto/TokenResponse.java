package com.finanzas.identity.adapter.in.web.dto;

/** Esquema TokenResponse del contrato: par de tokens más el usuario. */
public record TokenResponse(String accessToken, String refreshToken, long expiresIn, UserResponse user) {
}
