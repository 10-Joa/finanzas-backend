package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/** Cambiar mis propios datos. El nombre lo ven los demás; el color y el idioma, solo yo. */
public interface UpdateProfileUseCase {

    Mono<UserView> update(UserId userId, String name);

    Mono<UserView> updateAppearance(UserId userId, String accentColor);

    /** {@code es} o {@code en}. También cambia el de los correos. */
    Mono<UserView> updateLanguage(UserId userId, String language);
}
