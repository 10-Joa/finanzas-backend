package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import io.r2dbc.spi.Row;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de salida: membresías en PostgreSQL (tabla memberships). Toda consulta lleva el workspace_id. */
@Repository
class R2dbcMembershipRepository implements MembershipRepository {

    private static final String MEMBER_SELECT = "SELECT u.id, u.name, u.email, m.role, u.deletion_at IS NOT NULL AS leaving FROM memberships m "
            + "JOIN users u ON u.id = m.user_id WHERE m.workspace_id = :workspace";

    private final DatabaseClient db;

    R2dbcMembershipRepository(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<Membership> save(Membership membership) {
        return db.sql("INSERT INTO memberships (user_id, workspace_id, role) VALUES (:user, :workspace, :role)")
                .bind("user", membership.userId().value())
                .bind("workspace", membership.workspaceId().value())
                .bind("role", membership.role().name())
                .fetch().rowsUpdated()
                .thenReturn(membership);
    }

    @Override
    public Mono<Membership> find(UserId userId, WorkspaceId workspaceId) {
        return db.sql("SELECT user_id, workspace_id, role FROM memberships WHERE user_id = :user AND workspace_id = :workspace")
                .bind("user", userId.value())
                .bind("workspace", workspaceId.value())
                .map((row, metadata) -> new Membership(
                        new UserId(row.get("user_id", UUID.class)),
                        new WorkspaceId(row.get("workspace_id", UUID.class)),
                        Role.valueOf(row.get("role", String.class))))
                .one();
    }

    @Override
    public Flux<Member> listMembers(WorkspaceId workspaceId) {
        return db.sql(MEMBER_SELECT + " ORDER BY (m.role = 'OWNER') DESC, lower(u.name), u.email")
                .bind("workspace", workspaceId.value())
                .map((row, metadata) -> toMember(row))
                .all();
    }

    @Override
    public Mono<Member> findMember(WorkspaceId workspaceId, UserId userId) {
        return db.sql(MEMBER_SELECT + " AND m.user_id = :user")
                .bind("workspace", workspaceId.value())
                .bind("user", userId.value())
                .map((row, metadata) -> toMember(row))
                .one();
    }

    @Override
    public Mono<Void> lock(WorkspaceId workspaceId) {
        return db.sql("SELECT id FROM workspaces WHERE id = :workspace FOR NO KEY UPDATE")
                .bind("workspace", workspaceId.value())
                .fetch().one()
                .then();
    }

    @Override
    public Mono<Boolean> updateRole(WorkspaceId workspaceId, UserId userId, Role role) {
        return db.sql("UPDATE memberships SET role = :role WHERE workspace_id = :workspace AND user_id = :user AND role <> 'OWNER'")
                .bind("role", role.name())
                .bind("workspace", workspaceId.value())
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Boolean> remove(WorkspaceId workspaceId, UserId userId) {
        return delete(workspaceId, userId, "role <> 'OWNER'");
    }

    @Override
    public Mono<Boolean> removeOwner(WorkspaceId workspaceId, UserId userId) {
        return delete(workspaceId, userId, "role = 'OWNER'");
    }

    private Mono<Boolean> delete(WorkspaceId workspaceId, UserId userId, String role) {
        return db.sql("DELETE FROM memberships WHERE workspace_id = :workspace AND user_id = :user AND " + role)
                .bind("workspace", workspaceId.value())
                .bind("user", userId.value())
                .fetch().rowsUpdated()
                .map(rows -> rows > 0);
    }

    @Override
    public Mono<Boolean> isMemberByEmail(WorkspaceId workspaceId, EmailAddress email) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM memberships m JOIN users u ON u.id = m.user_id "
                        + "WHERE m.workspace_id = :workspace AND lower(u.email) = :email) AS found")
                .bind("workspace", workspaceId.value())
                .bind("email", email.value())
                .map((row, metadata) -> Boolean.TRUE.equals(row.get("found", Boolean.class)))
                .one();
    }

    private static Member toMember(Row row) {
        return new Member(
                new UserId(row.get("id", UUID.class)),
                row.get("name", String.class),
                new EmailAddress(row.get("email", String.class)),
                Role.valueOf(row.get("role", String.class)),
                Boolean.TRUE.equals(row.get("leaving", Boolean.class)));
    }
}
