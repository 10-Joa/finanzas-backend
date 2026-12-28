package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.UpdateProfileUseCase;
import com.finanzas.identity.application.port.in.UserView;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** El historial guarda quién fue, no su nombre: al cambiarlo, lo anterior también sale con el nuevo. */
@Service
class UpdateProfileService implements UpdateProfileUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateProfileService.class);

    private final UserRepository users;

    UpdateProfileService(UserRepository users) {
        this.users = users;
    }

    @Override
    public Mono<UserView> update(UserId userId, String name) {
        return Mono.defer(() -> users.findById(userId))
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                .flatMap(user -> {
                    User renamed = user.renamed(name);
                    return users.updateName(userId, renamed.name()).thenReturn(UserView.from(renamed));
                })
                .doOnSuccess(view -> log.info("Nombre cambiado user={}", userId.value()));
    }

    @Override
    public Mono<UserView> updateAppearance(UserId userId, String accentColor) {
        return Mono.defer(() -> {
            AccentColor color = AccentColor.of(accentColor);
            return users.findById(userId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                    .flatMap(user -> users.updateAccentColor(userId, color).thenReturn(UserView.from(user.withAccentColor(color))));
        });
    }

    @Override
    public Mono<UserView> updateLanguage(UserId userId, String language) {
        return Mono.defer(() -> {
            Language wanted = Language.parse(language);
            return users.findById(userId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                    .flatMap(user -> users.updateLanguage(userId, wanted).thenReturn(UserView.from(user.withLanguage(wanted))));
        });
    }
}
