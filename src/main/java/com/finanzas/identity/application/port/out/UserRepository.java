package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

public interface UserRepository {

    Mono<User> findByEmail(EmailAddress email);

    Mono<User> findById(UserId id);

    Mono<Boolean> existsByEmail(EmailAddress email);

    Mono<User> save(User user);

    Mono<Void> updatePasswordHash(UserId id, String passwordHash);
}
