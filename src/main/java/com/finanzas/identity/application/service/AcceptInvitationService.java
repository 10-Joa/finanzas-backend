package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.AcceptInvitationUseCase;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.ForbiddenException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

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

    AcceptInvitationService(InvitationLookup lookup, UserRepository users, MembershipRepository memberships,
                            InvitationRepository invitations, WorkspaceRepository workspaces, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.lookup = lookup;
        this.users = users;
        this.memberships = memberships;
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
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
                            return join(user, invitation);
                        }));
    }

    /**
     * Una sola transacción: se consume la invitación (solo si sigue pendiente, así un token sirve una vez aunque lleguen
     * dos aceptaciones a la vez) y se crea la membresía. La clave primaria (usuario, espacio) evita duplicados.
     */
    private Mono<WorkspaceView> join(User user, Invitation invitation) {
        Mono<WorkspaceView> action = memberships.find(user.id(), invitation.workspaceId()).hasElement().flatMap(already -> {
            if (already) {
                return Mono.<WorkspaceView>error(alreadyMember());
            }
            return invitations.markAccepted(invitation.id(), clock.instant()).flatMap(consumed -> {
                if (!consumed) {
                    return Mono.<WorkspaceView>error(InvitationLookup.invalidToken());
                }
                return memberships.save(new Membership(user.id(), invitation.workspaceId(), invitation.role()))
                        .then(Mono.defer(() -> changes.record(invitation.workspaceId(), user.id(), "member", user.id().value(), ChangeLog.CREATE,
                                Map.of("name", Map.of("after", user.name()), "role", Map.of("after", invitation.role().name())))))
                        .then(workspaces.findById(invitation.workspaceId()))
                        .switchIfEmpty(Mono.error(InvitationLookup::invalidToken))
                        .map(workspace -> new WorkspaceView(workspace, invitation.role()));
            });
        });
        return tx.inTransaction(action)
                .onErrorMap(DuplicateKeyException.class, e -> alreadyMember())
                .doOnSuccess(view -> log.info("Invitación aceptada user={} workspace={} invitación={} rol={}",
                        user.id().value(), invitation.workspaceId().value(), invitation.id(), invitation.role()));
    }

    private static ConflictException alreadyMember() {
        return new ConflictException("ALREADY_MEMBER", "Ya eres miembro de este espacio");
    }
}
