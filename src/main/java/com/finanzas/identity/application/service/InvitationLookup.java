package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Encuentra una invitación pendiente a partir de su token y arma su resumen. Lo comparten preview, accept, decline y /me/invitations. */
@Component
class InvitationLookup {

    private static final String UNKNOWN_INVITER = "Un miembro del espacio";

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

    /** Resumen para mostrar. Vacío si el espacio ya no existe. */
    Mono<InvitationPreviewView> details(Invitation invitation) {
        return workspaces.findById(invitation.workspaceId()).flatMap(workspace ->
                users.findById(invitation.invitedBy()).map(User::name).defaultIfEmpty(UNKNOWN_INVITER)
                        .flatMap(inviter -> users.existsByEmail(invitation.email()).map(hasAccount ->
                                new InvitationPreviewView(workspace.name(), inviter, invitation.role(),
                                        invitation.email().value(), hasAccount, invitation.expiresAt()))));
    }
}
