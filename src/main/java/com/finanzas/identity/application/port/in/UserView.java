package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;

/** Datos del usuario que se pueden mostrar (nunca el hash de la contraseña). */
public record UserView(UserId id, String email, String name, String locale, boolean emailVerified, Instant deletionAt,
                       AccentColor accentColor) {

    public static UserView from(User user) {
        return new UserView(user.id(), user.email().value(), user.name(), user.locale(), user.isEmailVerified(), user.deletionAt(),
                user.accentColor());
    }
}
