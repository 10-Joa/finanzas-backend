package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.PasswordResetTokenRepository;
import com.finanzas.identity.domain.PasswordResetToken;
import com.finanzas.shared.domain.UserId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: tokens de recuperación de contraseña (tabla password_reset_tokens). Solo se guarda el hash. */
@Repository
class R2dbcPasswordResetTokenRepository implements PasswordResetTokenRepository {

    private final DatabaseClient db;

    R2dbcPasswordResetTokenRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<PasswordResetToken> save(PasswordResetToken token) {
        return db.sql("INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at) VALUES (:id, :user, :hash, :expires)")
                .bind("id", token.id())
                .bind("user", token.userId().value())
                .bind("hash", token.tokenHash())
                .bind("expires", RowMapping.timestamp(token.expiresAt()))
                .fetch().rowsUpdated()
                .thenReturn(token);
    }

    @Override
    public Mono<PasswordResetToken> findByHash(String tokenHash) {
        return db.sql("SELECT id, user_id, token_hash, expires_at, used_at FROM password_reset_tokens WHERE token_hash = :hash")
                .bind("hash", tokenHash)
                .map((row, metadata) -> toToken(row))
                .one();
    }

    @Override
    public Mono<Boolean> consume(UUID id, Instant at) {
        return db.sql("UPDATE password_reset_tokens SET used_at = :at WHERE id = :id AND used_at IS NULL AND expires_at > :now")
                .bind("at", RowMapping.timestamp(at))
                .bind("now", RowMapping.timestamp(at))
                .bind("id", id)
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Void> revokeAllForUser(UserId userId, Instant at) {
        return db.sql("UPDATE password_reset_tokens SET used_at = :at WHERE user_id = :user AND used_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        return db.sql("DELETE FROM password_reset_tokens WHERE expires_at < :before")
                .bind("before", RowMapping.timestamp(before))
                .fetch().rowsUpdated();
    }

    private static PasswordResetToken toToken(Row row) {
        return new PasswordResetToken(
                row.get("id", UUID.class),
                new UserId(row.get("user_id", UUID.class)),
                row.get("token_hash", String.class),
                RowMapping.instant(row.get("expires_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("used_at", OffsetDateTime.class)));
    }
}
