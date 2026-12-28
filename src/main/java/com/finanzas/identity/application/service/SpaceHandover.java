package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** El dueño sale de su espacio y otro miembro pasa a ser el dueño. Se usa dentro de una transacción. */
@Component
class SpaceHandover {

    private final MembershipRepository memberships;
    private final WorkspaceRepository workspaces;
    private final ChangeLog changes;

    SpaceHandover(MembershipRepository memberships, WorkspaceRepository workspaces, ChangeLog changes) {
        this.memberships = memberships;
        this.workspaces = workspaces;
        this.changes = changes;
    }

    /** Quien también se va no puede recibir un espacio: se quedaría otra vez sin dueño. */
    static Mono<Member> staying(Member heir) {
        return heir.leaving()
                ? Mono.error(new BusinessRuleException("NEW_OWNER_LEAVING", heir.name() + " también va a eliminar su cuenta. Elige a otra persona"))
                : Mono.just(heir);
    }

    /** Quien deja un espacio propio conserva otro, suyo o compartido. */
    Mono<Void> requireAnother(UserId owner, WorkspaceId workspaceId) {
        return workspaces.findByMember(owner)
                .filter(space -> !space.workspace().id().equals(workspaceId) && space.workspace().deletion() == null)
                .next()
                .switchIfEmpty(Mono.error(() -> new BusinessRuleException("LAST_WORKSPACE",
                        "Es tu único espacio. Crea otro antes, o elimina tu cuenta")))
                .then();
    }

    /** {@code name}: cómo queda en el historial quien sale. */
    Mono<Void> handOver(WorkspaceId id, UserId owner, String name, Member heir) {
        // Primero sale: un espacio no puede tener dos dueños ni por un instante. Y si quien lo recibe acaba de irse, no se guarda nada
        return memberships.lock(id)
                .then(Mono.defer(() -> changed(memberships.removeOwner(id, owner))))
                .then(Mono.defer(() -> changed(memberships.updateRole(id, heir.userId(), Role.OWNER))))
                .then(Mono.defer(() -> changes.record(id, owner, "member", heir.userId().value(), ChangeLog.UPDATE,
                        Map.of("role", Map.of("before", heir.role().name(), "after", Role.OWNER.name())))))
                .then(Mono.defer(() -> left(id, owner, name, Role.OWNER)));
    }

    /** Otra petición cambió a los miembros entre que se leyeron y se escribieron. */
    static Mono<Void> changed(Mono<Boolean> written) {
        return written.flatMap(done -> done ? Mono.empty()
                : Mono.error(new ConflictException("MEMBERS_CHANGED", "Los miembros del espacio acaban de cambiar. Vuelve a intentarlo")));
    }

    Mono<Void> left(WorkspaceId id, UserId userId, String name, Role role) {
        return changes.record(id, userId, "member", userId.value(), ChangeLog.DELETE,
                Map.of("name", Map.of("before", name), "role", Map.of("before", role.name())));
    }
}
