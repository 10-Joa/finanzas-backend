package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.DeclineInvitationUseCase;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.Masks;
import java.time.Clock;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Quien recibe la invitación puede rechazarla sin tener cuenta: basta con el token. Queda registrada como revocada. */
@Service
class DeclineInvitationService implements DeclineInvitationUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeclineInvitationService.class);

    private final InvitationLookup lookup;
    private final InvitationRepository invitations;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;
    private final AccountDeletionRepository deletions;
    private final LostHeirs lostHeirs;
    private final DeletionNotices notices;

    DeclineInvitationService(InvitationLookup lookup, InvitationRepository invitations, TransactionRunner tx, Clock clock, ChangeLog changes,
                             AccountDeletionRepository deletions, LostHeirs lostHeirs, DeletionNotices notices) {
        this.lookup = lookup;
        this.invitations = invitations;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
        this.deletions = deletions;
        this.lostHeirs = lostHeirs;
        this.notices = notices;
    }

    @Override
    public Mono<Void> decline(String token) {
        return lookup.pendingByToken(token)
                .flatMap(invitation -> lookup.together(invitation).collectList()
                        .flatMap(all -> tx.inTransaction(lostHeirs.giveTime(Flux.fromIterable(all).concatMap(one -> deletions.promisedBy(one.id())))
                                .flatMap(lost -> Flux.fromIterable(all).concatMap(this::revoke).then(Mono.just(lost)))))
                        // Quien contaba con esa persona tiene que elegir a otra
                        .flatMap(lost -> notices.declined(invitation.email(), lost))
                        .doOnSuccess(done -> log.info("Invitación rechazada workspace={} invitación={}",
                                invitation.workspaceId().value(), invitation.id())));
    }

    private Mono<Void> revoke(Invitation invitation) {
        return invitations.markRevoked(invitation.id(), clock.instant())
                .flatMap(consumed -> consumed ? record(invitation) : Mono.error(InvitationLookup.invalidToken()));
    }

    private Mono<Void> record(Invitation invitation) {
        return changes.record(invitation.workspaceId(), null, "invitation", invitation.id(), ChangeLog.DELETE,
                Map.of("email", Map.of("before", Masks.email(invitation.email().value())), "role", Map.of("before", invitation.role().name())));
    }
}
