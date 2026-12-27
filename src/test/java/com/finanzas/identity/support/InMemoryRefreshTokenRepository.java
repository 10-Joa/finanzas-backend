package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.SessionStatus;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryRefreshTokenRepository implements RefreshTokenRepository {

    private final Map<UUID, RefreshToken> byId = new LinkedHashMap<>();

    public RefreshToken get(String hash) {
        return byId.values().stream().filter(t -> t.tokenHash().equals(hash)).findFirst().orElse(null);
    }

    public long activeCount(UserId userId) {
        return byId.values().stream().filter(t -> t.userId().equals(userId) && !t.isRevoked()).count();
    }

    public int count() {
        return byId.size();
    }

    @Override
    public Mono<RefreshToken> save(RefreshToken token) {
        return Mono.fromSupplier(() -> {
            byId.put(token.id(), token);
            return token;
        });
    }

    @Override
    public Mono<RefreshToken> findByHash(String tokenHash) {
        return Mono.justOrEmpty(get(tokenHash));
    }

    @Override
    public Mono<SessionStatus> status(UUID id) {
        RefreshToken t = byId.get(id);
        return Mono.just(t != null && !t.isRevoked() ? SessionStatus.OPEN : SessionStatus.CLOSED);
    }

    @Override
    public Mono<Boolean> revoke(UUID id, UUID replacedBy, Instant at) {
        return Mono.fromSupplier(() -> {
            RefreshToken t = byId.get(id);
            if (t == null || t.isRevoked()) {
                return false;
            }
            byId.put(id, new RefreshToken(t.id(), t.userId(), t.tokenHash(), t.expiresAt(), at, replacedBy, t.sessionStartedAt(), t.device()));
            return true;
        });
    }

    @Override
    public Mono<Void> replaceSuccessor(UUID id, UUID replacedBy) {
        return Mono.fromRunnable(() -> byId.computeIfPresent(id, (key, t) -> new RefreshToken(t.id(), t.userId(), t.tokenHash(),
                t.expiresAt(), t.revokedAt(), replacedBy, t.sessionStartedAt(), t.device())));
    }

    /** La última guardada es la usada más recientemente. */
    private List<RefreshToken> active(UserId userId) {
        return new ArrayList<>(byId.values()).reversed().stream().filter(t -> t.userId().equals(userId) && !t.isRevoked()).toList();
    }

    @Override
    public Flux<ActiveSession> findActive(UserId userId) {
        return Flux.fromIterable(active(userId)).map(t -> new ActiveSession(t.id(), t.device(), t.sessionStartedAt(), t.sessionStartedAt()));
    }

    @Override
    public Mono<Boolean> close(UserId userId, UUID id, Instant at) {
        return active(userId).stream().anyMatch(t -> t.id().equals(id)) ? revoke(id, null, at) : Mono.just(false);
    }

    @Override
    public Mono<Void> closeOthers(UserId userId, UUID keepId, Instant at) {
        return Flux.fromIterable(active(userId)).filter(t -> !t.id().equals(keepId)).concatMap(t -> revoke(t.id(), null, at)).then();
    }

    @Override
    public Mono<Void> closeOldest(UserId userId, int keep, Instant at) {
        return Flux.defer(() -> Flux.fromIterable(active(userId))).skip(keep).concatMap(t -> revoke(t.id(), null, at)).then();
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        int size = byId.size();
        byId.values().removeIf(t -> t.expiresAt().isBefore(before));
        return Mono.just((long) size - byId.size());
    }

    @Override
    public Mono<Void> revokeAllForUser(UserId userId, Instant at) {
        return Flux.fromIterable(active(userId)).concatMap(t -> revoke(t.id(), t.replacedBy(), at)).then();
    }
}
