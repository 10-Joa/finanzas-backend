package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import reactor.core.publisher.Mono;

public interface UserRepository {

    Mono<User> findByEmail(EmailAddress email);

    Mono<User> findById(UserId id);

    /**
     * Como {@link #findById}, y hasta terminar la transacción nadie más puede abrir, renovar ni cerrar sus sesiones o cambiar
     * su contraseña. Se llama ANTES de tocar los refresh tokens: siempre en ese orden no hay interbloqueos.
     */
    Mono<User> findByIdForUpdate(UserId id);

    Mono<Boolean> existsByEmail(EmailAddress email);

    Mono<User> save(User user);

    Mono<Void> updateName(UserId id, String name);

    Mono<Void> updateAccentColor(UserId id, AccentColor color);

    Mono<Void> updateLanguage(UserId id, Language language);

    Mono<Void> updatePasswordHash(UserId id, String passwordHash);

    /** Si ya estaba confirmado, conserva la fecha que tenía. */
    Mono<Void> markEmailVerified(UserId id, Instant at);
}
