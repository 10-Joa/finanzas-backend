package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.AccentColor;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.UserId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: usuarios en PostgreSQL (tabla users). Aquí, y solo aquí, vive el SQL. */
@Repository
class R2dbcUserRepository implements UserRepository {

    private static final String COLUMNS = "id, email, password_hash, name, locale, disabled_at, email_verified_at, deletion_at, accent_color";

    private final DatabaseClient db;

    R2dbcUserRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<User> findByEmail(EmailAddress email) {
        return db.sql("SELECT " + COLUMNS + " FROM users WHERE lower(email) = :email")
                .bind("email", email.value())
                .map((row, metadata) -> toUser(row))
                .one();
    }

    @Override
    public Mono<User> findById(UserId id) {
        return find(id, "");
    }

    /** NO KEY: guardar algo que solo cita a la persona (un movimiento, por ejemplo) no tiene que esperar. */
    @Override
    public Mono<User> findByIdForUpdate(UserId id) {
        return find(id, " FOR NO KEY UPDATE");
    }

    private Mono<User> find(UserId id, String lock) {
        return db.sql("SELECT " + COLUMNS + " FROM users WHERE id = :id" + lock)
                .bind("id", id.value())
                .map((row, metadata) -> toUser(row))
                .one();
    }

    @Override
    public Mono<Boolean> existsByEmail(EmailAddress email) {
        return db.sql("SELECT 1 AS one FROM users WHERE lower(email) = :email")
                .bind("email", email.value())
                .map((row, metadata) -> 1)
                .first()
                .hasElement();
    }

    @Override
    public Mono<User> save(User user) {
        var insert = db.sql("INSERT INTO users (id, email, password_hash, name, locale, email_verified_at) VALUES (:id, :email, :hash, :name, :locale, :verified)")
                .bind("id", user.id().value())
                .bind("email", user.email().value())
                .bind("hash", user.passwordHash())
                .bind("name", user.name())
                .bind("locale", user.locale());
        return (user.isEmailVerified() ? insert.bind("verified", RowMapping.timestamp(user.emailVerifiedAt())) : insert.bindNull("verified", OffsetDateTime.class))
                .fetch().rowsUpdated()
                .thenReturn(user);
    }

    @Override
    public Mono<Void> updateName(UserId id, String name) {
        return db.sql("UPDATE users SET name = :name, version = version + 1 WHERE id = :id")
                .bind("name", name)
                .bind("id", id.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> updateAccentColor(UserId id, AccentColor color) {
        return db.sql("UPDATE users SET accent_color = :color, version = version + 1 WHERE id = :id")
                .bind("color", color.name())
                .bind("id", id.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> updateLanguage(UserId id, Language language) {
        return db.sql("UPDATE users SET locale = :locale, version = version + 1 WHERE id = :id")
                .bind("locale", language.locale())
                .bind("id", id.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> updatePasswordHash(UserId id, String passwordHash) {
        return db.sql("UPDATE users SET password_hash = :hash, version = version + 1 WHERE id = :id")
                .bind("hash", passwordHash)
                .bind("id", id.value())
                .fetch().rowsUpdated()
                .then();
    }

    @Override
    public Mono<Void> markEmailVerified(UserId id, Instant at) {
        return db.sql("UPDATE users SET email_verified_at = :at, version = version + 1 WHERE id = :id AND email_verified_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("id", id.value())
                .fetch().rowsUpdated()
                .then();
    }

    private static User toUser(Row row) {
        return new User(
                new UserId(row.get("id", UUID.class)),
                new EmailAddress(row.get("email", String.class)),
                row.get("password_hash", String.class),
                row.get("name", String.class),
                row.get("locale", String.class),
                RowMapping.instant(row.get("disabled_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("email_verified_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("deletion_at", OffsetDateTime.class)),
                AccentColor.valueOf(row.get("accent_color", String.class)));
    }
}
