package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import reactor.core.publisher.Mono;

public class InMemoryUserRepository implements UserRepository {

    private final Map<UserId, User> byId = new LinkedHashMap<>();

    public List<User> all() {
        return new ArrayList<>(byId.values());
    }

    @Override
    public Mono<User> findByEmail(EmailAddress email) {
        return Mono.justOrEmpty(byId.values().stream().filter(u -> u.email().equals(email)).findFirst().orElse(null));
    }

    @Override
    public Mono<User> findById(UserId id) {
        return Mono.justOrEmpty(byId.get(id));
    }

    @Override
    public Mono<User> findByIdForUpdate(UserId id) {
        return findById(id);
    }

    @Override
    public Mono<Boolean> existsByEmail(EmailAddress email) {
        return Mono.just(byId.values().stream().anyMatch(u -> u.email().equals(email)));
    }

    @Override
    public Mono<User> save(User user) {
        byId.put(user.id(), user);
        return Mono.just(user);
    }

    @Override
    public Mono<Void> updateName(UserId id, String name) {
        byId.computeIfPresent(id, (key, user) -> user.renamed(name));
        return Mono.empty();
    }

    @Override
    public Mono<Void> updateAccentColor(UserId id, AccentColor color) {
        byId.computeIfPresent(id, (key, user) -> user.withAccentColor(color));
        return Mono.empty();
    }

    @Override
    public Mono<Void> updateLanguage(UserId id, Language language) {
        byId.computeIfPresent(id, (key, user) -> user.withLanguage(language));
        return Mono.empty();
    }

    @Override
    public Mono<Void> updatePasswordHash(UserId id, String passwordHash) {
        User current = byId.get(id);
        byId.put(id, new User(current.id(), current.email(), passwordHash, current.name(), current.locale(), current.disabledAt(),
                current.emailVerifiedAt(), current.deletionAt(), current.accentColor()));
        return Mono.empty();
    }

    @Override
    public Mono<Void> markEmailVerified(UserId id, Instant at) {
        byId.computeIfPresent(id, (key, user) -> user.isEmailVerified() ? user : user.withEmailVerified(at));
        return Mono.empty();
    }
}
