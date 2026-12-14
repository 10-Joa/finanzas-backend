package com.finanzas.identity.adapter.out.persistence;

import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.Membership;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Adaptador de salida: membresías en PostgreSQL (tabla memberships). */
@Repository
class R2dbcMembershipRepository implements MembershipRepository {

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
}
