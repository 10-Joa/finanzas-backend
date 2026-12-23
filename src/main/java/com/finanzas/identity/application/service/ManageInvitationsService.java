package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.InvitationView;
import com.finanzas.identity.application.port.in.ManageInvitationsUseCase;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ManageInvitationsService implements ManageInvitationsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageInvitationsService.class);

    private final WorkspaceAccessService access;
    private final InvitationRepository invitations;
    private final TransactionRunner tx;
    private final Clock clock;
    private final ChangeLog changes;

    ManageInvitationsService(WorkspaceAccessService access, InvitationRepository invitations, TransactionRunner tx, Clock clock, ChangeLog changes) {
        this.access = access;
        this.invitations = invitations;
        this.tx = tx;
        this.clock = clock;
        this.changes = changes;
    }

    /** Nunca lleva el enlace: en la base solo existe el hash del token. */
    @Override
    public Flux<InvitationView> listPending(UserId actor, WorkspaceId workspaceId) {
        return access.require(actor, workspaceId, Role.OWNER)
                .flatMapMany(owner -> invitations.listPending(workspaceId, clock.instant()))
                .map(invitation -> new InvitationView(invitation, null, null));
    }

    @Override
    public Mono<Void> revoke(UserId actor, WorkspaceId workspaceId, UUID invitationId) {
        return access.require(actor, workspaceId, Role.OWNER).flatMap(owner -> {
            Instant now = clock.instant();
            return invitations.findById(workspaceId, invitationId)
                    .filter(invitation -> invitation.isPending(now))
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("La invitación")))
                    .flatMap(invitation -> tx.inTransaction(invitations.markRevoked(invitation.id(), now)
                            .flatMap(consumed -> consumed ? changes.record(workspaceId, actor, "invitation", invitation.id(), ChangeLog.DELETE,
                                    Map.of("email", Map.of("before", Masks.email(invitation.email().value())), "role", Map.of("before", invitation.role().name()))).thenReturn(true) : Mono.just(false))))
                    .flatMap(revoked -> revoked
                            ? Mono.<Void>empty()
                            : Mono.<Void>error(new NotFoundException("La invitación")))
                    .doOnSuccess(done -> log.info("Invitación revocada user={} workspace={} invitación={}",
                            actor.value(), workspaceId.value(), invitationId));
        });
    }
}
