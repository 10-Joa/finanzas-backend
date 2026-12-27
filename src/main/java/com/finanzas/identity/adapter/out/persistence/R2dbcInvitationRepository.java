package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: invitaciones en PostgreSQL (tabla invitations). Solo se guarda el hash del token. */
@Repository
class R2dbcInvitationRepository implements InvitationRepository {

    private static final String COLUMNS = "id, workspace_id, email, role, token_hash, expires_at, accepted_at, revoked_at, "
            + "invited_by, created_at";
    private static final String PENDING = "accepted_at IS NULL AND revoked_at IS NULL AND expires_at > :now";

    private final DatabaseClient db;

    R2dbcInvitationRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Invitation> save(Invitation invitation) {
        return db.sql("INSERT INTO invitations (id, workspace_id, email, role, token_hash, expires_at, invited_by, created_at) "
                        + "VALUES (:id, :workspace, :email, :role, :hash, :expires, :invitedBy, :created)")
                .bind("id", invitation.id())
                .bind("workspace", invitation.workspaceId().value())
                .bind("email", invitation.email().value())
                .bind("role", invitation.role().name())
                .bind("hash", invitation.tokenHash())
                .bind("expires", RowMapping.timestamp(invitation.expiresAt()))
                .bind("invitedBy", invitation.invitedBy().value())
                .bind("created", RowMapping.timestamp(invitation.createdAt()))
                .fetch().rowsUpdated()
                .thenReturn(invitation);
    }

    @Override
    public Mono<Invitation> findById(WorkspaceId workspaceId, UUID id) {
        return db.sql("SELECT " + COLUMNS + " FROM invitations WHERE id = :id AND workspace_id = :workspace")
                .bind("id", id)
                .bind("workspace", workspaceId.value())
                .map((row, metadata) -> toInvitation(row))
                .one();
    }

    @Override
    public Mono<Invitation> findByTokenHash(String tokenHash) {
        return db.sql("SELECT " + COLUMNS + " FROM invitations WHERE token_hash = :hash")
                .bind("hash", tokenHash)
                .map((row, metadata) -> toInvitation(row))
                .one();
    }

    @Override
    public Mono<Boolean> existsPendingByEmail(WorkspaceId workspaceId, EmailAddress email, Instant now) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM invitations WHERE workspace_id = :workspace AND lower(email) = :email AND "
                        + PENDING + ") AS found")
                .bind("workspace", workspaceId.value())
                .bind("email", email.value())
                .bind("now", RowMapping.timestamp(now))
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    @Override
    public Mono<Void> revokeExpired(WorkspaceId workspaceId, EmailAddress email, Instant now) {
        return db.sql("UPDATE invitations SET revoked_at = :at WHERE workspace_id = :workspace AND lower(email) = :email "
                        + "AND accepted_at IS NULL AND revoked_at IS NULL AND expires_at <= :now")
                .bind("at", RowMapping.timestamp(now))
                .bind("workspace", workspaceId.value())
                .bind("email", email.value())
                .bind("now", RowMapping.timestamp(now))
                .fetch().rowsUpdated().then();
    }

    @Override
    public Flux<Invitation> listPending(WorkspaceId workspaceId, Instant now) {
        return db.sql("SELECT " + COLUMNS + " FROM invitations WHERE workspace_id = :workspace AND " + PENDING
                        + " ORDER BY created_at DESC")
                .bind("workspace", workspaceId.value())
                .bind("now", RowMapping.timestamp(now))
                .map((row, metadata) -> toInvitation(row))
                .all();
    }

    @Override
    public Flux<Invitation> findPendingByEmail(EmailAddress email, Instant now) {
        return db.sql("SELECT " + COLUMNS + " FROM invitations WHERE lower(email) = :email AND " + PENDING
                        + " ORDER BY created_at DESC")
                .bind("email", email.value())
                .bind("now", RowMapping.timestamp(now))
                .map((row, metadata) -> toInvitation(row))
                .all();
    }

    @Override
    public Mono<Boolean> markAccepted(UUID id, Instant at) {
        return db.sql("UPDATE invitations SET accepted_at = :at WHERE id = :id AND " + PENDING)
                .bind("at", RowMapping.timestamp(at))
                .bind("now", RowMapping.timestamp(at))
                .bind("id", id)
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Boolean> markRevoked(UUID id, Instant at) {
        return db.sql("UPDATE invitations SET revoked_at = :at WHERE id = :id AND " + PENDING)
                .bind("at", RowMapping.timestamp(at))
                .bind("now", RowMapping.timestamp(at))
                .bind("id", id)
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Void> revokeAll(WorkspaceId workspaceId, Instant at) {
        return db.sql("UPDATE invitations SET revoked_at = :at WHERE workspace_id = :workspace AND accepted_at IS NULL AND revoked_at IS NULL")
                .bind("at", RowMapping.timestamp(at))
                .bind("workspace", workspaceId.value())
                .fetch().rowsUpdated().then();
    }

    private static Invitation toInvitation(Row row) {
        return new Invitation(
                row.get("id", UUID.class),
                new WorkspaceId(row.get("workspace_id", UUID.class)),
                new EmailAddress(row.get("email", String.class)),
                Role.valueOf(row.get("role", String.class)),
                row.get("token_hash", String.class),
                RowMapping.instant(row.get("expires_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("accepted_at", OffsetDateTime.class)),
                RowMapping.instant(row.get("revoked_at", OffsetDateTime.class)),
                new UserId(row.get("invited_by", UUID.class)),
                RowMapping.instant(row.get("created_at", OffsetDateTime.class)));
    }
}
