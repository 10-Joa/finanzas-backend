package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.InvitationView;
import com.finanzas.identity.application.port.in.InviteMemberUseCase;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class InviteMemberService implements InviteMemberUseCase {

    private static final Logger log = LoggerFactory.getLogger(InviteMemberService.class);

    /** Correos al día: que nadie use las invitaciones para llenar buzones ajenos ni agotar la cuota de envío. */
    private static final int MAX_PER_INVITER = 20;
    private static final int MAX_PER_RECIPIENT = 3;

    private final RequestLimiter perInviter;
    private final RequestLimiter perRecipient;
    private final WorkspaceAccessService access;
    private final MembershipRepository memberships;
    private final InvitationRepository invitations;
    private final WorkspaceRepository workspaces;
    private final UserRepository users;
    private final OpaqueTokens opaqueTokens;
    private final SendEmailPort email;
    private final TransactionRunner tx;
    private final IdentityProperties properties;
    private final Clock clock;
    private final ChangeLog changes;
    private final EmailQuota quota;

    InviteMemberService(WorkspaceAccessService access, MembershipRepository memberships, InvitationRepository invitations,
                        WorkspaceRepository workspaces, UserRepository users, OpaqueTokens opaqueTokens,
                        SendEmailPort email, TransactionRunner tx, IdentityProperties properties, Clock clock, ChangeLog changes,
                        EmailQuota quota) {
        this.perInviter = new RequestLimiter(clock, MAX_PER_INVITER, Duration.ofDays(1));
        this.perRecipient = new RequestLimiter(clock, MAX_PER_RECIPIENT, Duration.ofDays(1));
        this.access = access;
        this.memberships = memberships;
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.users = users;
        this.opaqueTokens = opaqueTokens;
        this.email = email;
        this.tx = tx;
        this.properties = properties;
        this.clock = clock;
        this.changes = changes;
        this.quota = quota;
    }

    @Override
    public Mono<InvitationView> invite(UserId actor, WorkspaceId workspaceId, InviteMemberCommand command) {
        return access.require(actor, workspaceId, Role.OWNER).then(users.findById(actor)).flatMap(inviter -> {
            inviter.requireVerifiedEmail();
            EmailAddress address = new EmailAddress(command.email());
            Role role = Role.parseAssignable(command.role(), "role");
            Instant now = clock.instant();
            return memberships.isMemberByEmail(workspaceId, address).flatMap(isMember -> {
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
                            return tx.inTransaction(invitations.revokeExpired(workspaceId, address, now)
                                            .then(Mono.defer(() -> invitations.save(invitation)))
                                            .then(Mono.defer(() -> changes.record(workspaceId, actor, "invitation", invitation.id(),
                                                    ChangeLog.CREATE, Map.of("email", Map.of("after", Masks.email(invitation.email().value())), "role", Map.of("after", invitation.role().name())))))
                                            .thenReturn(invitation))
                                    // Dos a la vez al mismo correo: el índice único deja pasar solo una.
                                    .onErrorMap(DuplicateKeyException.class, e -> pendingInvitation())
                                    .then(Mono.defer(() -> sendEmail && mayEmail(actor, address) ? sendEmail(address, inviter.name(), workspace.name(), role, link) : Mono.just(false)))
                                    .map(sent -> new InvitationView(invitation, link, sent))
                                    .doOnSuccess(view -> log.info(
                                            "Invitación creada user={} workspace={} invitación={} rol={} correo={} enviado={}",
                                            actor.value(), workspaceId.value(), invitation.id(), role,
                                            Masks.email(address.value()), view.emailSent()));
                        });
    }

    /** Pasado el límite la invitación se crea igual y {@code emailSent} es {@code false}: queda el enlace para compartir. */
    private boolean mayEmail(UserId actor, EmailAddress address) {
        boolean allowed = perInviter.use(actor.value().toString()).isEmpty() && perRecipient.use(address.value()).isEmpty()
                && quota.tryUse();
        if (!allowed) {
            log.warn("Correo de invitación omitido: demasiados envíos user={} correo={}", actor.value(), Masks.email(address.value()));
        }
        return allowed;
    }

    private Mono<Boolean> sendEmail(EmailAddress address, String inviterName, String workspaceName, Role role, String link) {
        return email.send(EmailTemplates.invitation(address.value(), inviterName, workspaceName, role, link))
                .onErrorResume(error -> {
                    log.error("No se pudo enviar el correo de invitación correo={}", Masks.email(address.value()), error);
                    return Mono.just(false);
                });
    }

    private static ConflictException pendingInvitation() {
        return new ConflictException("INVITATION_PENDING", "Ya hay una invitación pendiente para ese correo");
    }
}
