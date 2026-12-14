package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Mono;

public class InMemoryRefreshTokenRepository implements RefreshTokenRepository {

    private final Map<UUID, RefreshToken> byId = new LinkedHashMap<>();

    public RefreshToken get(String hash) {
        return byId.values().stream().filter(t -> t.tokenHash().equals(hash)).findFirst().orElse(null);
    }

    public long activeCount(UserId userId) {
        return byId.values().stream().filter(t -> t.userId().equals(userId) && !t.isRevoked()).count();
    }

    @Override
    public Mono<RefreshToken> save(RefreshToken token) {
        byId.put(token.id(), token);
        return Mono.just(token);
    }

    @Override
    public Mono<RefreshToken> findByHash(String tokenHash) {
        return Mono.justOrEmpty(get(tokenHash));
    }

    @Override
    public Mono<Boolean> isActive(UUID id) {
        RefreshToken t = byId.get(id);
        return Mono.just(t != null && !t.isRevoked());
    }

    @Override
    public Mono<Void> revoke(UUID id, UUID replacedBy, Instant at) {
        RefreshToken t = byId.get(id);
        if (t != null && !t.isRevoked()) {
            byId.put(id, new RefreshToken(t.id(), t.userId(), t.tokenHash(), t.expiresAt(), at, replacedBy));
        }
        return Mono.empty();
    }

    @Override
    public Mono<Void> revokeAllForUser(UserId userId, Instant at) {
        for (RefreshToken t : new java.util.ArrayList<>(byId.values())) {
            if (t.userId().equals(userId) && !t.isRevoked()) {
                byId.put(t.id(), new RefreshToken(t.id(), t.userId(), t.tokenHash(), t.expiresAt(), at, t.replacedBy()));
            }
        }
        return Mono.empty();
    }
}
