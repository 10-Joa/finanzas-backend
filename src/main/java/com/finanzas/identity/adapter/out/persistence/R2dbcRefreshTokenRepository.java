package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.domain.ActiveSession;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.SessionStatus;
import com.finanzas.shared.domain.UserId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: refresh tokens en PostgreSQL (tabla refresh_tokens). Solo se guarda el hash. */
@Repository
class R2dbcRefreshTokenRepository implements RefreshTokenRepository {

    private final DatabaseClient db;

    R2dbcRefreshTokenRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<RefreshToken> save(RefreshToken token) {
        return db.sql("INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at, session_started_at, device) "
                        + "VALUES (:id, :user, :hash, :expires, :started, nullif(:device, ''))")
                .bind("id", token.id())
                .bind("user", token.userId().value())
                .bind("hash", token.tokenHash())
                .bind("expires", RowMapping.timestamp(token.expiresAt()))
                .bind("started", RowMapping.timestamp(token.sessionStartedAt()))
                .bind("device", token.device() == null ? "" : token.device())
                .fetch().rowsUpdated()
                .thenReturn(token);
    }

    @Override
    public Mono<RefreshToken> findByHash(String tokenHash) {
        return db.sql("SELECT id, user_id, token_hash, expires_at, revoked_at, replaced_by, session_started_at, device "
                        + "FROM refresh_tokens WHERE token_hash = :hash")
                .bind("hash", tokenHash)
                .map((row, metadata) -> toToken(row))
                .one();
    }

    @Override
    public Mono<SessionStatus> status(UUID id) {
        return db.sql("SELECT u.deletion_at IS NOT NULL AS leaving FROM refresh_tokens t JOIN users u ON u.id = t.user_id "
                        + "WHERE t.id = :id AND t.revoked_at IS NULL AND t.expires_at > now() AND u.disabled_at IS NULL")
                .bind("id", id)
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("leaving", Boolean.class)) ? SessionStatus.LEAVING : SessionStatus.OPEN)
                .first()
                .defaultIfEmpty(SessionStatus.CLOSED);
    }

    @Override
    public Mono<Boolean> revoke(UUID id, UUID replacedBy, Instant at) {
        DatabaseClient.GenericExecuteSpec spec = db
                .sql("UPDATE refresh_tokens SET revoked_at = :at, replaced_by = :replacedBy WHERE id = :id AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("id", id);
        spec = replacedBy == null ? spec.bindNull("replacedBy", UUID.class) : spec.bind("replacedBy", replacedBy);
        return spec.fetch().rowsUpdated().map(rows -> rows > 0);
    }

    @Override
    public Mono<Void> replaceSuccessor(UUID id, UUID replacedBy) {
        return db.sql("UPDATE refresh_tokens SET replaced_by = :replacedBy WHERE id = :id AND replaced_by IS NOT NULL")
                .bind("replacedBy", replacedBy)
                .bind("id", id)
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> revokeAllForUser(UserId userId, Instant at) {
        return db.sql("UPDATE refresh_tokens SET revoked_at = :at WHERE user_id = :user AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Flux<ActiveSession> findActive(UserId userId) {
        return db.sql("SELECT id, device, session_started_at, created_at FROM refresh_tokens "
                        + "WHERE user_id = :user AND revoked_at IS NULL AND expires_at > now() ORDER BY created_at DESC, id")
                .bind("user", userId.value())
                .map(row -> new ActiveSession(row.get("id", UUID.class), row.get("device", String.class),
                        RowMapping.instant(row.get("session_started_at", OffsetDateTime.class)),
                        RowMapping.instant(row.get("created_at", OffsetDateTime.class))))
                .all();
    }

    @Override
    public Mono<Boolean> close(UserId userId, UUID id, Instant at) {
        return db.sql("UPDATE refresh_tokens SET revoked_at = :at WHERE id = :id AND user_id = :user AND revoked_at IS NULL "
                        + "AND expires_at > now()")
                .bind("at", RowMapping.timestamp(at))
                .bind("id", id)
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Void> closeOthers(UserId userId, UUID keepId, Instant at) {
        return db.sql("UPDATE refresh_tokens SET revoked_at = :at WHERE user_id = :user AND id <> :keep AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("user", userId.value())
                .bind("keep", keepId)
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> closeOldest(UserId userId, int keep, Instant at) {
        return db.sql("UPDATE refresh_tokens SET revoked_at = :at WHERE id IN (SELECT id FROM refresh_tokens "
                        + "WHERE user_id = :user AND revoked_at IS NULL AND expires_at > now() ORDER BY created_at DESC, id OFFSET :keep)")
                .bind("at", RowMapping.timestamp(at))
                .bind("user", userId.value())
                .bind("keep", keep)
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        return db.sql("DELETE FROM refresh_tokens WHERE expires_at < :before")
                .bind("before", RowMapping.timestamp(before))
                .fetch().rowsUpdated();
    }

    private static RefreshToken toToken(Row row) {
        return new RefreshToken(
                row.get("id", UUID.class),
                new UserId(row.get("user_id", UUID.class)),
                row.get("token_hash", String.class),
                RowMapping.instant(row.get("expires_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("revoked_at", OffsetDateTime.class)),
                row.get("replaced_by", UUID.class),
                RowMapping.instant(row.get("session_started_at", OffsetDateTime.class)),
                row.get("device", String.class));
    }
}
