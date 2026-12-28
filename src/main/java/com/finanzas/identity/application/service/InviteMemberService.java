package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.InvitationView;
import com.finanzas.identity.application.port.in.InviteMemberUseCase;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class InviteMemberService implements InviteMemberUseCase {

    private static final Logger log = LoggerFactory.getLogger(InviteMemberService.class);

    private final WorkspaceAccessService access;
    private final MembershipRepository memberships;
    private final InvitationRepository invitations;
    private final WorkspaceRepository workspaces;
    private final UserRepository users;
    private final OpaqueTokens opaqueTokens;
    private final InvitationMail mail;
    private final PasswordConfirmation passwords;
    private final SpaceHandover handover;
    private final TransactionRunner tx;
    private final IdentityProperties properties;
    private final Clock clock;
    private final ChangeLog changes;

    InviteMemberService(WorkspaceAccessService access, MembershipRepository memberships, InvitationRepository invitations,
                        WorkspaceRepository workspaces, UserRepository users, OpaqueTokens opaqueTokens,
                        InvitationMail mail, PasswordConfirmation passwords, SpaceHandover handover, TransactionRunner tx, IdentityProperties properties, Clock clock, ChangeLog changes) {
        this.access = access;
        this.memberships = memberships;
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.users = users;
        this.opaqueTokens = opaqueTokens;
        this.mail = mail;
        this.passwords = passwords;
        this.handover = handover;
        this.tx = tx;
        this.properties = properties;
        this.clock = clock;
        this.changes = changes;
    }

    @Override
    public Mono<InvitationView> invite(UserId actor, WorkspaceId workspaceId, InviteMemberCommand command) {
        return access.require(actor, workspaceId, Role.OWNER).then(users.findById(actor)).flatMap(inviter -> {
            inviter.requireVerifiedEmail();
            EmailAddress address = new EmailAddress(command.email());
            boolean givesIt = "OWNER".equalsIgnoreCase(command.role() == null ? "" : command.role().strip());
            Role role = givesIt ? Role.OWNER : Role.parseAssignable(command.role(), "role");
            Mono<?> confirmed = givesIt ? passwords.confirm(actor, command.password()).then(Mono.defer(() -> handover.requireAnother(actor, workspaceId))) : Mono.empty();
            Instant now = clock.instant();
            return confirmed.then(Mono.defer(() -> memberships.isMemberByEmail(workspaceId, address))).flatMap(isMember -> {
                if (isMember) {
                    return Mono.<InvitationView>error(
                            new ConflictException("ALREADY_MEMBER", "Esa persona ya es miembro del espacio"));
                }
                return invitations.existsPendingByEmail(workspaceId, address, now).flatMap(pending -> {
                    if (pending) {
                        return Mono.<InvitationView>error(pendingInvitation());
                    }
                    return issue(inviter, workspaceId, address, role, now, command.sendEmail());
                });
            });
        });
    }

    private Mono<InvitationView> issue(User inviter, WorkspaceId workspaceId, EmailAddress address, Role role, Instant now,
                                       boolean sendEmail) {
        UserId actor = inviter.id();
        return workspaces.findById(workspaceId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                .flatMap(workspace -> {
                            String token = opaqueTokens.generate();
                            Invitation invitation = Invitation.issue(workspaceId, address, role,
                                    opaqueTokens.hash(token), actor, now);
                            String link = properties.frontendUrl() + "/invitations#token=" + token;
                            // El correo sale después de guardar: si falla, la invitación existe y el dueño puede compartir el enlace.
                            return tx.inTransaction(requireStaying(actor, workspaceId)
                                            .then(Mono.defer(() -> invitations.revokeExpired(workspaceId, address, now)))
                                            // A una sola persona a la vez
                                            .then(Mono.defer(() -> invitation.givesOwnership() ? invitations.revokeForOwner(workspaceId, now) : Mono.empty()))
                                            .then(Mono.defer(() -> invitations.save(invitation)))
                                            .then(Mono.defer(() -> changes.record(workspaceId, actor, "invitation", invitation.id(),
                                                    ChangeLog.CREATE, Map.of("email", Map.of("after", Masks.email(invitation.email().value())), "role", Map.of("after", invitation.role().name())))))
                                            .thenReturn(invitation))
                                    // Dos a la vez al mismo correo: el índice único deja pasar solo una.
                                    .onErrorMap(DuplicateKeyException.class, e -> pendingInvitation())
                                    .then(Mono.defer(() -> sendEmail && mail.allowed(actor, address)
                                            ? EmailTexts.forAddress(users, address, inviter).flatMap(texts -> mail.send(invitation.givesOwnership()
                                                    ? texts.ownerInvitation(address.value(), inviter.name(), List.of(workspace.name()), List.of(), null, link)
                                                    : texts.invitation(address.value(), inviter.name(), workspace.name(), role, link)))
                                                    // Queda el enlace para compartir
                                                    .onErrorReturn(false)
                                            : Mono.just(false)))
                                    .map(sent -> new InvitationView(invitation, link, sent))
                                    .doOnSuccess(view -> log.info(
                                            "Invitación creada user={} workspace={} invitación={} rol={} correo={} enviado={}",
                                            actor.value(), workspaceId.value(), invitation.id(), role,
                                            Masks.email(address.value()), view.emailSent()));
                        });
    }

    /** Si el espacio o la cuenta de su dueño se van a eliminar, ya nadie puede entrar. Reserva al dueño: pedirlo a la vez espera. */
    private Mono<Void> requireStaying(UserId owner, WorkspaceId workspaceId) {
        return users.findByIdForUpdate(owner)
                .flatMap(user -> workspaces.findById(workspaceId).filter(space -> user.deletionAt() == null && !space.isBeingDeleted()))
                .switchIfEmpty(Mono.error(() -> new ConflictException("DELETION_SCHEDULED",
                        "No se puede invitar a un espacio que se va a eliminar o a cambiar de dueño")))
                .then();
    }

    private static ConflictException pendingInvitation() {
        return new ConflictException("INVITATION_PENDING", "Ya hay una invitación pendiente para ese correo");
    }
}
