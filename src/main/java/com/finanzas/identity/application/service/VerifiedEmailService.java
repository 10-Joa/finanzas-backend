package com.finanzas.identity.application.service;

import com.finanzas.identity.api.VerifiedEmail;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class VerifiedEmailService implements VerifiedEmail {

    private final UserRepository users;

    VerifiedEmailService(UserRepository users) {
        this.users = users;
    }

    @Override
    public Mono<Void> toUpload(UserId user) {
        return find(user).doOnNext(User::requireVerifiedEmailForFiles).then();
    }

    @Override
    public Mono<Void> toDownload(UserId user) {
        return find(user).filter(found -> found.deletionAt() == null).doOnNext(User::requireVerifiedEmailForFiles).then();
    }

    private Mono<User> find(UserId user) {
        return users.findById(user).switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")));
    }
}
