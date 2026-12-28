package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ManageMembersUseCase;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class ManageMembersService implements ManageMembersUseCase {

    private static final Logger log = LoggerFactory.getLogger(ManageMembersService.class);

    private final WorkspaceAccessService access;
    private final MembershipRepository memberships;
    private final TransactionRunner tx;
    private final ChangeLog changes;
    private final AccountDeletionRepository deletions;
    private final LostHeirs lostHeirs;
    private final DeletionNotices notices;

    ManageMembersService(WorkspaceAccessService access, MembershipRepository memberships, TransactionRunner tx, ChangeLog changes,
                         AccountDeletionRepository deletions, LostHeirs lostHeirs, DeletionNotices notices) {
        this.access = access;
        this.memberships = memberships;
        this.tx = tx;
        this.changes = changes;
        this.deletions = deletions;
        this.lostHeirs = lostHeirs;
        this.notices = notices;
    }

    @Override
    public Flux<Member> list(UserId actor, WorkspaceId workspaceId) {
        return access.require(actor, workspaceId, Role.VIEWER).flatMapMany(m -> memberships.listMembers(workspaceId));
    }

    @Override
    public Mono<Member> changeRole(UserId actor, WorkspaceId workspaceId, UserId target, String role) {
        return access.require(actor, workspaceId, Role.OWNER).flatMap(owner -> {
            Role newRole = Role.parseAssignable(role, "role");
            return tx.inTransaction(memberships.lock(workspaceId).then(Mono.defer(() -> memberships.findMember(workspaceId, target)))
                    .switchIfEmpty(Mono.error(ManageMembersService::memberNotFound))
                    .flatMap(member -> {
                        if (member.isOwner()) {
                            return Mono.<Member>error(new BusinessRuleException("CANNOT_CHANGE_OWNER",
                                    "No se puede cambiar el rol del dueño del espacio"));
                        }
                        return SpaceHandover.changed(memberships.updateRole(workspaceId, target, newRole))
                                .then(Mono.defer(() -> member.role() == newRole ? Mono.empty()
                                        : changes.record(workspaceId, actor, "member", target.value(), ChangeLog.UPDATE,
                                                Map.of("role", Map.of("before", member.role().name(), "after", newRole.name())))))
                                .thenReturn(member.withRole(newRole));
                    }))
                    .doOnSuccess(member -> log.info("Rol de miembro cambiado user={} workspace={} miembro={} rol={}",
                            actor.value(), workspaceId.value(), target.value(), newRole));
        });
    }

    @Override
    public Mono<Void> remove(UserId actor, WorkspaceId workspaceId, UserId target) {
        // Quitarse a sí mismo es salir del espacio: lo puede hacer cualquier miembro (el dueño no).
        return access.require(actor, workspaceId, actor.equals(target) ? Role.VIEWER : Role.OWNER).flatMap(allowed ->
                memberships.findMember(workspaceId, target)
                        .switchIfEmpty(Mono.error(ManageMembersService::memberNotFound))
                        .flatMap(member -> {
                            if (member.isOwner()) {
                                return Mono.<Void>error(new BusinessRuleException("CANNOT_REMOVE_OWNER",
                                        "No se puede quitar al dueño del espacio"));
                            }
                            // Si lo quita el dueño ya lo sabe, y si se estaba yendo ya se le avisó
                            Flux<PromisedSpace> promised = actor.equals(target) && !member.leaving()
                                    ? deletions.promisedTo(target).filter(space -> space.workspaceId().equals(workspaceId))
                                    : Flux.empty();
                            return tx.inTransaction(lostHeirs.giveTime(promised).flatMap(spaces -> memberships.lock(workspaceId)
                                    .then(Mono.defer(() -> SpaceHandover.changed(memberships.remove(workspaceId, target))))
                                    .then(Mono.defer(() -> changes.record(workspaceId, actor, "member", target.value(), ChangeLog.DELETE,
                                            Map.of("name", Map.of("before", member.name()), "role", Map.of("before", member.role().name())))))
                                    .thenReturn(spaces)))
                                    .flatMap(spaces -> notices.heirLeft(target, EmailTexts.HeirLoss.LEFT, spaces));
                        })
                        .doOnSuccess(done -> log.info("Miembro quitado user={} workspace={} miembro={}",
                                actor.value(), workspaceId.value(), target.value())));
    }

    private static NotFoundException memberNotFound() {
        return new NotFoundException("MEMBER_NOT_FOUND", "Esa persona no es miembro del espacio");
    }
}
