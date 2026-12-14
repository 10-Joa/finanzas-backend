package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.GetCurrentUserQuery;
import com.finanzas.identity.application.port.in.UserView;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class GetCurrentUserService implements GetCurrentUserQuery {

    private final UserRepository users;

    GetCurrentUserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public Mono<UserView> get(UserId userId) {
        return users.findById(userId)
                .map(UserView::from)
                .switchIfEmpty(Mono.error(new NotFoundException("El usuario")));
    }
}
