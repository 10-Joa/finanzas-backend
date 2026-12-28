package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Invita a alguien de fuera a quedarse con un espacio cuando su dueño elimine su cuenta. */
@Component
class HeirInvitations {

    private final MembershipRepository memberships;
    private final InvitationRepository invitations;
    private final WorkspaceRepository workspaces;
    private final UserRepository users;
    private final OpaqueTokens tokens;
    private final InvitationMail mail;
    private final IdentityProperties properties;
    private final ChangeLog changes;
    private final Clock clock;

    HeirInvitations(MembershipRepository memberships, InvitationRepository invitations, WorkspaceRepository workspaces, UserRepository users, OpaqueTokens tokens,
                    InvitationMail mail, IdentityProperties properties, ChangeLog changes, Clock clock) {
        this.memberships = memberships;
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.users = users;
        this.tokens = tokens;
        this.mail = mail;
        this.properties = properties;
        this.changes = changes;
        this.clock = clock;
    }

    /** Lo que se puede saber antes de escribir a nadie. */
    Mono<Void> check(User owner, WorkspaceId workspaceId, EmailAddress address) {
        return Mono.defer(() -> {
            owner.requireVerifiedEmail();
            return memberships.isMemberByEmail(workspaceId, address).flatMap(member -> member
                    ? Mono.<Void>error(new ConflictException("ALREADY_MEMBER", "Esa persona ya es miembro del espacio: elígela en la lista"))
                    : Mono.empty());
        });
    }

    /**
     * Dentro de la transacción que programa la eliminación. Un solo correo por persona, con todos los espacios que recibiría: el
     * enlace responde por todos. {@code already}: los que además recibirá por ser ya miembro. A la dueña se le cierra la sesión y no verá ese enlace: si el correo no sale, no se guarda nada.
     */
    Mono<Void> invite(User owner, EmailAddress address, List<SpaceDecision> spaces, List<String> already, Instant until) {
        String token = tokens.generate();
        LocalDate day = until.atZone(ZoneId.of(properties.defaultTimezone())).toLocalDate();
        return Flux.fromIterable(spaces).index()
                // Las demás guardan otro que nadie conoce
                .concatMap(space -> save(owner, address, space.getT2(), space.getT1() == 0 ? token : tokens.generate(), until))
                .collectList()
                .flatMap(names -> mail.allowed(owner.id(), address)
                        ? EmailTexts.forAddress(users, address, owner).flatMap(texts -> mail.send(texts.ownerInvitation(address.value(), owner.name(), names, already,
                                day, properties.frontendUrl() + "/invitations#token=" + token))).onErrorMap(error -> notSent(address))
                        : Mono.error(notSent(address)))
                .then();
    }

    /** Devuelve el nombre del espacio. */
    private Mono<String> save(User owner, EmailAddress address, SpaceDecision space, String token, Instant until) {
        Invitation invitation = Invitation.forHeir(space.invitationId(), space.workspaceId(), address, tokens.hash(token), owner.id(), clock.instant(), until);
        return invitations.save(invitation)
                .then(Mono.defer(() -> changes.record(space.workspaceId(), owner.id(), "invitation", invitation.id(), ChangeLog.CREATE,
                        Map.of("email", Map.of("after", Masks.email(address.value())), "role", Map.of("after", invitation.role().name())))))
                .then(Mono.defer(() -> workspaces.findById(space.workspaceId()))).map(Workspace::name);
    }

    private static BusinessRuleException notSent(EmailAddress address) {
        return new BusinessRuleException("INVITATION_NOT_SENT",
                "No pudimos enviar la invitación a " + address.value() + ". No se guardó nada: prueba más tarde o elige otra cosa");
    }
}
