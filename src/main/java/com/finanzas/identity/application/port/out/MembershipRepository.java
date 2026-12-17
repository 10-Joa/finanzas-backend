package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface MembershipRepository {

    Mono<Membership> save(Membership membership);

    /** La membresía de la persona en el espacio, o vacío si no pertenece. */
    Mono<Membership> find(UserId userId, WorkspaceId workspaceId);

    /** Miembros del espacio con nombre y correo: primero el dueño, luego por nombre. */
    Flux<Member> listMembers(WorkspaceId workspaceId);

    Mono<Member> findMember(WorkspaceId workspaceId, UserId userId);

    Mono<Void> updateRole(WorkspaceId workspaceId, UserId userId, Role role);

    Mono<Void> remove(WorkspaceId workspaceId, UserId userId);

    /** ¿Ya hay en el espacio un miembro con ese correo? */
    Mono<Boolean> isMemberByEmail(WorkspaceId workspaceId, EmailAddress email);
}
