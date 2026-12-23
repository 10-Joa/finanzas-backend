package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.EmailVerificationTokenRepository;
import com.finanzas.identity.domain.EmailVerificationToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: enlaces para confirmar el correo (tabla email_verification_tokens). Solo se guarda el hash. */
@Repository
class R2dbcEmailVerificationTokenRepository implements EmailVerificationTokenRepository {

    private final DatabaseClient db;

    R2dbcEmailVerificationTokenRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<EmailVerificationToken> save(EmailVerificationToken token) {
        return db.sql("INSERT INTO email_verification_tokens (id, user_id, token_hash, expires_at) VALUES (:id, :user, :hash, :expires)")
                .bind("id", token.id())
                .bind("user", token.userId().value())
                .bind("hash", token.tokenHash())
                .bind("expires", RowMapping.timestamp(token.expiresAt()))
                .fetch().rowsUpdated()
                .thenReturn(token);
    }

    @Override
    public Mono<Boolean> consume(UserId userId, String tokenHash, Instant at) {
        return db.sql("UPDATE email_verification_tokens SET used_at = :at "
                        + "WHERE token_hash = :hash AND user_id = :user AND used_at IS NULL AND expires_at > :now")
                .bind("at", RowMapping.timestamp(at))
                .bind("now", RowMapping.timestamp(at))
                .bind("hash", tokenHash)
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        return db.sql("DELETE FROM email_verification_tokens WHERE expires_at < :before")
                .bind("before", RowMapping.timestamp(before))
                .fetch().rowsUpdated();
    }
}
