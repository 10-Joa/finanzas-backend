package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.domain.PasswordResetToken;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

public class InMemoryPasswordResetTokenRepository implements PasswordResetTokenRepository {

    private final Map<UUID, PasswordResetToken> byId = new LinkedHashMap<>();

    public int count() {
        return byId.size();
    }

    @Override
    public Mono<PasswordResetToken> save(PasswordResetToken token) {
        byId.put(token.id(), token);
        return Mono.just(token);
    }

    @Override
    public Mono<PasswordResetToken> findByHash(String tokenHash) {
        return Mono.justOrEmpty(byId.values().stream().filter(t -> t.tokenHash().equals(tokenHash)).findFirst().orElse(null));
    }

    @Override
    public Mono<Void> markUsed(UUID id, Instant at) {
        PasswordResetToken t = byId.get(id);
        byId.put(id, new PasswordResetToken(t.id(), t.userId(), t.tokenHash(), t.expiresAt(), at));
        return Mono.empty();
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        int size = byId.size();
        byId.values().removeIf(t -> t.expiresAt().isBefore(before));
        return Mono.just((long) size - byId.size());
    }
}
