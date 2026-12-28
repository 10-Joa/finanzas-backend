package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface WorkspaceRepository {

    Mono<Workspace> save(Workspace workspace);

    /** El espacio, o vacío si no existe o fue borrado. */
    Mono<Workspace> findById(WorkspaceId id);

    /** Guarda los ajustes (nombre, moneda, zona, semana, criterio de tarjetas y módulos) de un espacio existente. */
    Mono<Workspace> update(Workspace workspace);

    /** Los que son suyos, también por eliminarse. Hasta terminar la transacción, otra cuenta de la misma persona espera. */
    Mono<Long> countOwnedForUpdate(UserId userId);

    /** Los espacios a los que pertenece la persona, con su rol en cada uno (el más antiguo primero). */
    Flux<UserWorkspace> findByMember(UserId userId);

    /** Un espacio junto con el rol de una persona en él. */
    record UserWorkspace(Workspace workspace, Role role) {
    }
}
