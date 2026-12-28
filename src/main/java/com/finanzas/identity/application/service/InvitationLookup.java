package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Encuentra una invitación pendiente a partir de su token y arma su resumen. Lo comparten preview, accept, decline y /me/invitations. */
@Component
class InvitationLookup {

    private final InvitationRepository invitations;
    private final WorkspaceRepository workspaces;
    private final UserRepository users;
    private final OpaqueTokens opaqueTokens;
    private final Clock clock;

    InvitationLookup(InvitationRepository invitations, WorkspaceRepository workspaces, UserRepository users,
                     OpaqueTokens opaqueTokens, Clock clock) {
        this.invitations = invitations;
        this.workspaces = workspaces;
        this.users = users;
        this.opaqueTokens = opaqueTokens;
        this.clock = clock;
    }

    /** Token inexistente, vencido, usado o revocado: siempre el mismo 404, para no revelar cuál fue el caso. */
    static NotFoundException invalidToken() {
        return new NotFoundException("TOKEN_INVALID_OR_EXPIRED", "La invitación no existe, venció o ya no es válida");
    }

    Mono<Invitation> pendingByToken(String token) {
        return Mono.defer(() -> {
            if (token == null || token.isBlank()) {
                throw new ValidationException("token", "El token es obligatorio");
            }
            Instant now = clock.instant();
            return invitations.findByTokenHash(opaqueTokens.hash(token.strip()))
                    .filter(invitation -> invitation.isPending(now))
                    .switchIfEmpty(Mono.error(InvitationLookup::invalidToken));
        });
    }

    /**
     * Todas las que responde ese enlace, con la suya primero: quien elimina su cuenta puede dejar varios espacios a la misma
     * persona, y se contesta una sola vez.
     */
    Flux<Invitation> together(Invitation invitation, User inviter) {
        return invitation.givesOwnership() && inviter.deletionAt() != null
                ? Flux.concat(Mono.just(invitation), invitations.findPendingByEmail(invitation.email(), clock.instant())
                        .filter(other -> other.givesOwnership() && other.invitedBy().equals(inviter.id()) && !other.id().equals(invitation.id())))
                : Flux.just(invitation);
    }

    Flux<Invitation> together(Invitation invitation) {
        return users.findById(invitation.invitedBy()).flatMapMany(inviter -> together(invitation, inviter)).defaultIfEmpty(invitation);
    }

    /** Resumen para mostrar. Vacío si el espacio ya no existe. */
    Mono<InvitationPreviewView> details(Invitation invitation) {
        return workspaces.findById(invitation.workspaceId()).flatMap(workspace ->
                users.findById(invitation.invitedBy()).map(Optional::of).defaultIfEmpty(Optional.empty())
                        .flatMap(inviter -> Mono.zip(users.existsByEmail(invitation.email()), otherSpaces(invitation), RequestLanguage.current()).map(found ->
                                new InvitationPreviewView(workspace.name(), inviter.map(User::name).orElse(found.getT3().pick("Un miembro del espacio", "A member of the space")), invitation.role(),
                                        invitation.email().value(), found.getT1(), invitation.expiresAt(),
                                        invitation.givesOwnership() ? inviter.map(User::deletionAt).orElse(null) : null, found.getT2()))));
    }

    private Mono<List<String>> otherSpaces(Invitation invitation) {
        return together(invitation).skip(1).concatMap(other -> workspaces.findById(other.workspaceId())).map(Workspace::name).collectList();
    }
}
