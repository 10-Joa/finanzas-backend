package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ValidateSessionQuery;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.domain.SessionStatus;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Cada access token lleva el id de su sesión (el refresh token con el que nació). Mientras esa sesión no se anule
 * (por renovar, cerrar sesión, cambiar o restablecer la contraseña) el token sirve; en cuanto se anula, deja de servir.
 */
@Service
class ValidateSessionService implements ValidateSessionQuery {

    private final RefreshTokenRepository refreshTokens;

    ValidateSessionService(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Override
    public Mono<SessionStatus> status(UUID sessionId) {
        return refreshTokens.status(sessionId);
    }
}
