package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.DeclineInvitationUseCase;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.shared.application.TransactionRunner;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** Quien recibe la invitación puede rechazarla sin tener cuenta: basta con el token. Queda registrada como revocada. */
@Service
class DeclineInvitationService implements DeclineInvitationUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeclineInvitationService.class);

    private final InvitationLookup lookup;
    private final InvitationRepository invitations;
    private final TransactionRunner tx;
    private final Clock clock;

    DeclineInvitationService(InvitationLookup lookup, InvitationRepository invitations, TransactionRunner tx, Clock clock) {
        this.lookup = lookup;
        this.invitations = invitations;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    public Mono<Void> decline(String token) {
        return lookup.pendingByToken(token)
                .flatMap(invitation -> tx.inTransaction(invitations.markRevoked(invitation.id(), clock.instant()))
                        .flatMap(consumed -> consumed
                                ? Mono.<Void>empty()
                                : Mono.<Void>error(InvitationLookup.invalidToken()))
                        .doOnSuccess(done -> log.info("Invitación rechazada workspace={} invitación={}",
                                invitation.workspaceId().value(), invitation.id())));
    }
}
