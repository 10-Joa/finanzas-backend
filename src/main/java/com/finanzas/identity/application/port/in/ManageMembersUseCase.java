package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.Member;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Miembros de un espacio: listar (VIEWER), cambiar el rol y quitar (solo el dueño; cualquiera puede quitarse a sí mismo). El dueño no se cambia ni se quita. */
public interface ManageMembersUseCase {

    Flux<Member> list(UserId actor, WorkspaceId workspaceId);

    /** role llega como texto: solo EDITOR o VIEWER. */
    Mono<Member> changeRole(UserId actor, WorkspaceId workspaceId, UserId target, String role);

    Mono<Void> remove(UserId actor, WorkspaceId workspaceId, UserId target);
}
