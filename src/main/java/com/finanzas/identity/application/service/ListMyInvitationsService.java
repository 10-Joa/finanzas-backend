package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.InvitationPreviewView;
import com.finanzas.identity.application.port.in.ListMyInvitationsQuery;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ListMyInvitationsService implements ListMyInvitationsQuery {

    private final UserRepository users;
    private final InvitationRepository invitations;
    private final MembershipRepository memberships;
    private final InvitationLookup lookup;
    private final Clock clock;

    ListMyInvitationsService(UserRepository users, InvitationRepository invitations, MembershipRepository memberships,
                             InvitationLookup lookup, Clock clock) {
        this.users = users;
        this.invitations = invitations;
        this.memberships = memberships;
        this.lookup = lookup;
        this.clock = clock;
    }

    @Override
    public Flux<InvitationPreviewView> list(UserId userId) {
        return users.findById(userId)
                .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                .doOnNext(User::requireVerifiedEmail)
                .flatMapMany(user -> invitations.findPendingByEmail(user.email(), clock.instant())
                        .concatMap(invitation -> memberships.find(userId, invitation.workspaceId()).hasElement()
                                .flatMap(isMember -> isMember
                                        ? Mono.<InvitationPreviewView>empty()
                                        : lookup.details(invitation))));
    }
}
