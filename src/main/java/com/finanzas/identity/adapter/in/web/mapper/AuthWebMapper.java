package com.finanzas.identity.adapter.in.web.mapper;

import com.finanzas.identity.adapter.in.web.dto.TokenResponse;
import com.finanzas.identity.adapter.in.web.dto.UserResponse;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.UserView;

/** Convierte los resultados de los casos de uso en las respuestas del contrato. */
public final class AuthWebMapper {

    private AuthWebMapper() {
    }

    public static UserResponse toResponse(UserView user) {
        return new UserResponse(user.id().value(), user.email(), user.name(), user.locale(), user.emailVerified(), user.deletionAt(),
                user.accentColor().name());
    }

    public static TokenResponse toResponse(AuthSession session) {
        return new TokenResponse(session.accessToken(), session.refreshToken(), session.expiresInSeconds(), toResponse(session.user()));
    }
}
