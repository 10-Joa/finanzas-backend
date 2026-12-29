package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: eliminación de cuentas y espacios en PostgreSQL (deletion_at de cada uno, y account_deletion_spaces). */
@Repository
class R2dbcAccountDeletionRepository implements AccountDeletionRepository {

    /** Todo lo que solo tiene sentido mientras la cuenta existe. */
    private static final List<String> OWN_TABLES = List.of("refresh_tokens", "password_reset_tokens", "email_verification_tokens",
            "memberships", "account_deletion_spaces");

    /** Las invitaciones a quedarse con un espacio de quien se va, sin responder. */
    private static final String PROMISING = "accepted_at IS NULL AND revoked_at IS NULL "
            + "AND id IN (SELECT invitation_id FROM account_deletion_spaces WHERE user_id = :user)";

    private final DatabaseClient db;

    R2dbcAccountDeletionRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Void> schedule(UserId userId, Instant at, List<SpaceDecision> decisions) {
        return db.sql("UPDATE users SET deletion_at = GREATEST(deletion_at, :at), version = version + 1 WHERE id = :id")
                .bind("at", RowMapping.timestamp(at))
                .bind("id", userId.value())
                .fetch().rowsUpdated()
                .then(Mono.defer(() -> deleteOf("account_deletion_spaces", userId)))
                .thenMany(Flux.fromIterable(decisions).concatMap(decision -> insert(userId, decision)))
                .then();
    }

    private Mono<Void> insert(UserId userId, SpaceDecision decision) {
        var insert = db.sql("INSERT INTO account_deletion_spaces (workspace_id, user_id, new_owner_id, invitation_id) VALUES (:workspace, :user, :heir, :invitation)")
                .bind("workspace", decision.workspaceId().value())
                .bind("user", userId.value());
        insert = decision.invitationId() == null ? insert.bindNull("invitation", UUID.class) : insert.bind("invitation", decision.invitationId());
        return (decision.newOwner() == null ? insert.bindNull("heir", UUID.class) : insert.bind("heir", decision.newOwner().value()))
                .fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> cancel(UserId userId) {
        return db.sql("UPDATE users SET deletion_at = NULL, deletion_reminded_at = NULL, version = version + 1 WHERE id = :id AND deletion_at IS NOT NULL")
                .bind("id", userId.value())
                .fetch().rowsUpdated()
                .then(Mono.defer(() -> db.sql("UPDATE invitations SET revoked_at = now() WHERE " + PROMISING)
                        .bind("user", userId.value()).fetch().rowsUpdated()))
                .then(Mono.defer(() -> deleteOf("account_deletion_spaces", userId)));
    }

    @Override
    public Mono<Void> postpone(UserId userId, Instant at) {
        // El correo que cuenta por qué se movió ya dice la fecha: sirve de recordatorio
        return db.sql("UPDATE users SET deletion_at = :at, deletion_reminded_at = now(), version = version + 1 WHERE id = :id AND deletion_at < :at")
                .bind("at", RowMapping.timestamp(at)).bind("id", userId.value()).fetch().rowsUpdated()
                .filter(rows -> rows > 0)
                .flatMap(moved -> db.sql("UPDATE invitations SET expires_at = :at WHERE " + PROMISING)
                        .bind("at", RowMapping.timestamp(at)).bind("user", userId.value()).fetch().rowsUpdated())
                .then();
    }

    @Override
    public Flux<SpaceDecision> decisions(UserId userId) {
        return db.sql("SELECT workspace_id, new_owner_id, invitation_id FROM account_deletion_spaces WHERE user_id = :user")
                .bind("user", userId.value())
                .map((row, metadata) -> {
                    UUID heir = row.get("new_owner_id", UUID.class);
                    return new SpaceDecision(new WorkspaceId(row.get("workspace_id", UUID.class)), heir == null ? null : new UserId(heir),
                            row.get("invitation_id", UUID.class));
                })
                .all();
    }

    @Override
    public Flux<PromisedSpace> promisedTo(UserId heir) {
        return db.sql("SELECT w.id, w.name, o.id AS owner_id, o.deletion_at FROM account_deletion_spaces d "
                        + "JOIN workspaces w ON w.id = d.workspace_id AND w.deletion_at IS NULL "
                        + "JOIN users o ON o.id = d.user_id AND o.deletion_at IS NOT NULL "
                        + "JOIN memberships h ON h.workspace_id = w.id AND h.user_id = d.new_owner_id "
                        + "WHERE d.new_owner_id = :heir")
                .bind("heir", heir.value())
                .map((row, metadata) -> toPromised(row))
                .all();
    }

    @Override
    public Flux<PromisedSpace> promisedTo(EmailAddress invited) {
        return db.sql("SELECT w.id, w.name, o.id AS owner_id, o.deletion_at FROM account_deletion_spaces d "
                        + "JOIN workspaces w ON w.id = d.workspace_id AND w.deletion_at IS NULL "
                        + "JOIN users o ON o.id = d.user_id AND o.deletion_at IS NOT NULL "
                        + "JOIN invitations i ON i.id = d.invitation_id AND i.accepted_at IS NULL AND i.revoked_at IS NULL "
                        + "WHERE lower(i.email) = :email")
                .bind("email", invited.value())
                .map((row, metadata) -> toPromised(row))
                .all();
    }

    /** Las invitaciones a quedarse con sus espacios duran lo mismo que la cuenta. */
    @Override
    public Mono<Long> giveTimeToRemind(Instant now, Instant at) {
        return db.sql("WITH late AS (UPDATE users SET deletion_at = :at, version = version + 1 WHERE deletion_at <= :now "
                        + "AND deletion_reminded_at IS NULL AND email_verified_at IS NOT NULL AND disabled_at IS NULL RETURNING id), "
                        + "promised AS (UPDATE invitations SET expires_at = :at WHERE accepted_at IS NULL AND revoked_at IS NULL AND id IN "
                        + "(SELECT d.invitation_id FROM account_deletion_spaces d JOIN late ON late.id = d.user_id)) "
                        + "SELECT count(*) AS n FROM late")
                .bind("now", RowMapping.timestamp(now)).bind("at", RowMapping.timestamp(at))
                .map(row -> row.get("n", Long.class)).one();
    }

    @Override
    public Flux<UserId> findToRemind(Instant now, Instant until) {
        return db.sql("SELECT id FROM users WHERE deletion_at > :now AND deletion_at <= :until AND deletion_reminded_at IS NULL "
                        + "AND disabled_at IS NULL ORDER BY deletion_at LIMIT 100")
                .bind("now", RowMapping.timestamp(now)).bind("until", RowMapping.timestamp(until))
                .map((row, metadata) -> new UserId(row.get("id", UUID.class)))
                .all()
                .collectList().flatMapIterable(all -> all);
    }

    @Override
    public Mono<Void> markReminded(UserId userId, Instant at) {
        return db.sql("UPDATE users SET deletion_reminded_at = :at WHERE id = :id AND deletion_at IS NOT NULL")
                .bind("at", RowMapping.timestamp(at)).bind("id", userId.value()).fetch().rowsUpdated().then();
    }

    @Override
    public Flux<PromisedSpace> promisedBy(UUID invitationId) {
        return db.sql("SELECT w.id, w.name, o.id AS owner_id, o.deletion_at FROM account_deletion_spaces d "
                        + "JOIN workspaces w ON w.id = d.workspace_id AND w.deletion_at IS NULL "
                        + "JOIN users o ON o.id = d.user_id AND o.deletion_at IS NOT NULL WHERE d.invitation_id = :invitation")
                .bind("invitation", invitationId)
                .map((row, metadata) -> toPromised(row))
                .all();
    }

    private static PromisedSpace toPromised(Row row) {
        return new PromisedSpace(new WorkspaceId(row.get("id", UUID.class)), row.get("name", String.class),
                new UserId(row.get("owner_id", UUID.class)), RowMapping.instant(row.get("deletion_at", OffsetDateTime.class)), false);
    }

    @Override
    public Mono<Void> heirAccepted(UUID invitationId, UserId heir) {
        return db.sql("UPDATE account_deletion_spaces SET new_owner_id = :heir, invitation_id = NULL WHERE invitation_id = :invitation")
                .bind("heir", heir.value()).bind("invitation", invitationId).fetch().rowsUpdated().then();
    }

    @Override
    public Flux<UserId> findDue(Instant now) {
        return db.sql("SELECT id FROM users WHERE deletion_at <= :now AND disabled_at IS NULL ORDER BY deletion_at")
                .bind("now", RowMapping.timestamp(now))
                .map((row, metadata) -> new UserId(row.get("id", UUID.class)))
                .all()
                .collectList().flatMapIterable(all -> all);
    }

    @Override
    public Mono<Void> scheduleWorkspace(WorkspaceId workspaceId, Instant at) {
        return db.sql("UPDATE workspaces SET deletion_at = :at, version = version + 1 WHERE id = :id")
                .bind("at", RowMapping.timestamp(at)).bind("id", workspaceId.value()).fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> cancelWorkspace(WorkspaceId workspaceId) {
        return db.sql("UPDATE workspaces SET deletion_at = NULL, version = version + 1 WHERE id = :id AND deletion_at IS NOT NULL")
                .bind("id", workspaceId.value()).fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> forgetWorkspace(WorkspaceId workspaceId) {
        return cancelWorkspace(workspaceId).then(Mono.defer(() -> db.sql("DELETE FROM account_deletion_spaces WHERE workspace_id = :id")
                .bind("id", workspaceId.value()).fetch().rowsUpdated().then()));
    }

    @Override
    public Flux<WorkspaceId> findDueWorkspaces(Instant now) {
        return db.sql("SELECT id FROM workspaces WHERE deletion_at <= :now ORDER BY deletion_at")
                .bind("now", RowMapping.timestamp(now))
                .map((row, metadata) -> new WorkspaceId(row.get("id", UUID.class)))
                .all()
                .collectList().flatMapIterable(all -> all);
    }

    @Override
    public Mono<Boolean> deleteWorkspaceIfDue(WorkspaceId workspaceId, Instant now) {
        return db.sql("DELETE FROM workspaces WHERE id = :id AND deletion_at <= :now")
                .bind("id", workspaceId.value()).bind("now", RowMapping.timestamp(now)).fetch().rowsUpdated().map(rows -> rows > 0);
    }

    /** Las demás tablas se borran con él: todas lo citan con ON DELETE CASCADE. */
    @Override
    public Mono<Void> deleteWorkspace(WorkspaceId workspaceId) {
        return db.sql("DELETE FROM workspaces WHERE id = :id").bind("id", workspaceId.value()).fetch().rowsUpdated().then();
    }

    @Override
    public Mono<Void> erase(User before, User erased, Instant now) {
        return db.sql("UPDATE users SET email = :email, password_hash = :hash, name = :name, disabled_at = :at, email_verified_at = NULL, "
                        + "deletion_at = NULL, version = version + 1 WHERE id = :id")
                .bind("email", erased.email().value())
                .bind("hash", erased.passwordHash())
                .bind("name", erased.name())
                .bind("at", RowMapping.timestamp(now))
                .bind("id", before.id().value())
                .fetch().rowsUpdated()
                .thenMany(Flux.fromIterable(OWN_TABLES).concatMap(table -> deleteOf(table, before.id())))
                .then(Mono.defer(() -> db.sql("DELETE FROM invitations WHERE lower(email) = :email").bind("email", before.email().value())
                        .fetch().rowsUpdated()))
                .then(Mono.defer(() -> db.sql("UPDATE invitations SET revoked_at = :at WHERE invited_by = :id AND accepted_at IS NULL "
                                + "AND revoked_at IS NULL")
                        .bind("at", RowMapping.timestamp(now)).bind("id", before.id().value())
                        .fetch().rowsUpdated()))
                .then();
    }

    private Mono<Void> deleteOf(String table, UserId userId) {
        return db.sql("DELETE FROM " + table + " WHERE user_id = :user").bind("user", userId.value()).fetch().rowsUpdated().then();
    }
}
