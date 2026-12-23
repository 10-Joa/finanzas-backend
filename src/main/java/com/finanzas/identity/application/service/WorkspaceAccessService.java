package com.finanzas.identity.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceAccessResolver;
import com.finanzas.identity.api.WorkspaceOwnerAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Quién es miembro de qué espacio y con qué rol. Tiene dos usos: el filtro de {@code X-Workspace-Id} (por la puerta
 * pública {@link WorkspaceAccessResolver}) y los casos de uso de este módulo cuando el espacio llega en la ruta
 * ({@link #require}).
 */
@Service
class WorkspaceAccessService implements WorkspaceAccessResolver, WorkspaceOwnerAccess {

    private final MembershipRepository memberships;

    WorkspaceAccessService(MembershipRepository memberships) {
        this.memberships = memberships;
    }

    @Override
    public Mono<WorkspaceAccess> resolve(UserId userId, WorkspaceId workspaceId) {
        return memberships.find(userId, workspaceId).map(WorkspaceAccessService::toAccess);
    }

    @Override
    public Mono<WorkspaceAccess> ownerOf(WorkspaceId workspaceId) {
        return memberships.listMembers(workspaceId)
                .filter(Member::isOwner)
                .next()
                .map(owner -> new WorkspaceAccess(workspaceId, owner.userId(), WorkspaceRole.OWNER));
    }

    /**
     * Exige ser miembro (si no, 403 NOT_A_MEMBER) y tener al menos el rol indicado (si no, 403 ROLE_INSUFFICIENT).
     * Devuelve la membresía para saber el rol real.
     */
    Mono<Membership> require(UserId userId, WorkspaceId workspaceId, Role minimum) {
        return memberships.find(userId, workspaceId)
                .switchIfEmpty(Mono.error(() -> new ForbiddenException("NOT_A_MEMBER", "No perteneces a este espacio")))
                .map(membership -> {
                    RoleGuard.require(toAccess(membership), WorkspaceRole.valueOf(minimum.name()));
                    return membership;
                });
    }

    private static WorkspaceAccess toAccess(Membership membership) {
        return new WorkspaceAccess(membership.workspaceId(), membership.userId(), WorkspaceRole.valueOf(membership.role().name()));
    }
}
