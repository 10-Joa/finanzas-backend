package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.shared.domain.UserId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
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
        return db.sql("INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at) VALUES (:id, :user, :hash, :expires)")
                .bind("id", token.id())
                .bind("user", token.userId().value())
                .bind("hash", token.tokenHash())
                .bind("expires", RowMapping.timestamp(token.expiresAt()))
                .fetch().rowsUpdated()
                .thenReturn(token);
    }

    @Override
    public Mono<RefreshToken> findByHash(String tokenHash) {
        return db.sql("SELECT id, user_id, token_hash, expires_at, revoked_at, replaced_by FROM refresh_tokens WHERE token_hash = :hash")
                .bind("hash", tokenHash)
                .map((row, metadata) -> toToken(row))
                .one();
    }

    @Override
    public Mono<Boolean> isActive(UUID id) {
        return db.sql("SELECT 1 AS one FROM refresh_tokens WHERE id = :id AND revoked_at IS NULL AND expires_at > now()")
                .bind("id", id)
                .map((row, metadata) -> 1)
                .first()
                .hasElement();
    }

    @Override
    public Mono<Void> revoke(UUID id, UUID replacedBy, Instant at) {
        DatabaseClient.GenericExecuteSpec spec = db
                .sql("UPDATE refresh_tokens SET revoked_at = :at, replaced_by = :replacedBy WHERE id = :id AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("id", id);
        spec = replacedBy == null ? spec.bindNull("replacedBy", UUID.class) : spec.bind("replacedBy", replacedBy);
        return spec.fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> revokeAllForUser(UserId userId, Instant at) {
        return db.sql("UPDATE refresh_tokens SET revoked_at = :at WHERE user_id = :user AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .then();
    }

    private static RefreshToken toToken(Row row) {
        return new RefreshToken(
                row.get("id", UUID.class),
                new UserId(row.get("user_id", UUID.class)),
                row.get("token_hash", String.class),
                RowMapping.instant(row.get("expires_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("revoked_at", OffsetDateTime.class)),
                row.get("replaced_by", UUID.class));
    }
}
