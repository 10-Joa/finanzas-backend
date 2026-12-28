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

    /**
     * Hasta terminar la transacción nadie más cambia quién está en el espacio ni con qué rol. Va antes de leer a los miembros y,
     * si también se reserva a una persona, después de ella: siempre en ese orden, para que dos peticiones no se esperen entre sí.
     */
    Mono<Void> lock(WorkspaceId workspaceId);

    /** {@code false} si ya no es miembro o es el dueño: no cambia nada. */
    Mono<Boolean> updateRole(WorkspaceId workspaceId, UserId userId, Role role);

    /** {@code false} si ya no es miembro o es el dueño: no quita a nadie. */
    Mono<Boolean> remove(WorkspaceId workspaceId, UserId userId);

    /** Solo al traspasar el espacio, que enseguida tiene otro. {@code false} si ya no era el dueño. */
    Mono<Boolean> removeOwner(WorkspaceId workspaceId, UserId userId);

    /** ¿Ya hay en el espacio un miembro con ese correo? */
    Mono<Boolean> isMemberByEmail(WorkspaceId workspaceId, EmailAddress email);
}
