package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.AcceptInvitationUseCase;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuples;

@Service
class AcceptInvitationService implements AcceptInvitationUseCase {

    private static final Logger log = LoggerFactory.getLogger(AcceptInvitationService.class);

    private final InvitationLookup lookup;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final InvitationRepository invitations;
    private final WorkspaceRepository workspaces;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;
    private final AccountDeletionRepository deletions;
    private final SpaceHandover handover;
    private final DeletionNotices notices;

    AcceptInvitationService(InvitationLookup lookup, UserRepository users, MembershipRepository memberships,
                            InvitationRepository invitations, WorkspaceRepository workspaces, TransactionRunner tx, Clock clock, ChangeLog changes,
                            AccountDeletionRepository deletions, SpaceHandover handover, DeletionNotices notices) {
        this.lookup = lookup;
        this.users = users;
        this.memberships = memberships;
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
        this.deletions = deletions;
        this.handover = handover;
        this.notices = notices;
    }

    /**
     * El token por sí solo no basta: la cuenta que acepta debe tener el mismo correo al que se invitó, y confirmado. Aceptar no
     * lo confirma, porque quien invita también conoce el enlace.
     */
    @Override
    public Mono<WorkspaceView> accept(UserId userId, String token) {
        return lookup.pendingByToken(token).flatMap(invitation ->
                users.findById(userId)
                        .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                        .flatMap(user -> {
                            if (!user.email().equals(invitation.email())) {
                                return Mono.<WorkspaceView>error(new ForbiddenException("INVITATION_EMAIL_MISMATCH",
                                        "Tu cuenta no tiene el correo al que se envió la invitación"));
                            }
                            user.requireVerifiedEmail();
                            return invitation.givesOwnership() ? inherit(user, invitation) : join(user, invitation, invitation.role());
                        }));
    }

    /**
     * Una sola transacción: se consume la invitación (solo si sigue pendiente, así un token sirve una vez aunque lleguen
     * dos aceptaciones a la vez) y se crea la membresía. La clave primaria (usuario, espacio) evita duplicados.
     */
    private Mono<WorkspaceView> join(User user, Invitation invitation, Role role) {
        Mono<WorkspaceView> action = memberships.find(user.id(), invitation.workspaceId()).hasElement().flatMap(already -> {
            if (already) {
                return Mono.<WorkspaceView>error(alreadyMember());
            }
            return invitations.markAccepted(invitation.id(), clock.instant()).flatMap(consumed -> {
                if (!consumed) {
                    return Mono.<WorkspaceView>error(InvitationLookup.invalidToken());
                }
                return memberships.save(new Membership(user.id(), invitation.workspaceId(), role))
                        .then(Mono.defer(() -> changes.record(invitation.workspaceId(), user.id(), "member", user.id().value(), ChangeLog.CREATE,
                                Map.of("name", Map.of("after", user.name()), "role", Map.of("after", role.name())))))
                        .then(workspaces.findById(invitation.workspaceId()))
                        .switchIfEmpty(Mono.error(InvitationLookup::invalidToken))
                        .map(workspace -> new WorkspaceView(workspace, role));
            });
        });
        return tx.inTransaction(action)
                .onErrorMap(DuplicateKeyException.class, e -> alreadyMember())
                .doOnSuccess(view -> log.info("Invitación aceptada user={} workspace={} invitación={} rol={}",
                        user.id().value(), invitation.workspaceId().value(), invitation.id(), role));
    }

    /**
     * Quien la envió debe seguir siendo el dueño. Si está eliminando su cuenta, el espacio será de quien acepta cuando llegue el
     * día, y entra como editor; si no, pasa en este momento. Reserva al dueño: que no se elimine ni elija a otra persona a la vez.
     */
    private Mono<WorkspaceView> inherit(User heir, Invitation invitation) {
        WorkspaceId id = invitation.workspaceId();
        return tx.inTransaction(users.findByIdForUpdate(invitation.invitedBy())
                        .filterWhen(owner -> memberships.find(owner.id(), id).map(membership -> membership.role() == Role.OWNER).defaultIfEmpty(false))
                        .switchIfEmpty(Mono.error(InvitationLookup::invalidToken))
                        .flatMap(owner -> lookup.together(invitation, owner).concatMap(one -> take(heir, owner, one)).collectList()
                                .map(views -> Tuples.of(owner, views))))
                .flatMap(done -> notices.ownerFound(done.getT1(), heir.name(), done.getT2().stream().map(view -> view.workspace().name()).toList())
                        .thenReturn(done.getT2().getFirst()));
    }

    private Mono<WorkspaceView> take(User heir, User owner, Invitation invitation) {
        WorkspaceId id = invitation.workspaceId();
        return join(heir, invitation, Role.EDITOR).flatMap(joined -> owner.deletionAt() != null
                ? deletions.heirAccepted(invitation.id(), heir.id()).thenReturn(joined)
                : handover.handOver(id, owner.id(), owner.name(), new Member(heir.id(), heir.name(), heir.email(), Role.EDITOR, false))
                        .thenReturn(new WorkspaceView(joined.workspace(), Role.OWNER)));
    }

    private static ConflictException alreadyMember() {
        return new ConflictException("ALREADY_MEMBER", "Ya eres miembro de este espacio");
    }
}
