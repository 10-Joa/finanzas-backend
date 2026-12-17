package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.ManageMembersUseCase;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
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

    ManageMembersService(WorkspaceAccessService access, MembershipRepository memberships, TransactionRunner tx) {
        this.access = access;
        this.memberships = memberships;
        this.tx = tx;
    }

    @Override
    public Flux<Member> list(UserId actor, WorkspaceId workspaceId) {
        return access.require(actor, workspaceId, Role.VIEWER).flatMapMany(m -> memberships.listMembers(workspaceId));
    }

    @Override
    public Mono<Member> changeRole(UserId actor, WorkspaceId workspaceId, UserId target, String role) {
        return access.require(actor, workspaceId, Role.OWNER).flatMap(owner -> {
            Role newRole = Role.parseAssignable(role, "role");
            return memberships.findMember(workspaceId, target)
                    .switchIfEmpty(Mono.error(ManageMembersService::memberNotFound))
                    .flatMap(member -> {
                        if (member.isOwner()) {
                            return Mono.<Member>error(new BusinessRuleException("CANNOT_CHANGE_OWNER",
                                    "No se puede cambiar el rol del dueño del espacio"));
                        }
                        return tx.inTransaction(memberships.updateRole(workspaceId, target, newRole))
                                .thenReturn(member.withRole(newRole));
                    })
                    .doOnSuccess(member -> log.info("Rol de miembro cambiado user={} workspace={} miembro={} rol={}",
                            actor.value(), workspaceId.value(), target.value(), newRole));
        });
    }

    @Override
    public Mono<Void> remove(UserId actor, WorkspaceId workspaceId, UserId target) {
        return access.require(actor, workspaceId, Role.OWNER).flatMap(owner ->
                memberships.findMember(workspaceId, target)
                        .switchIfEmpty(Mono.error(ManageMembersService::memberNotFound))
                        .flatMap(member -> {
                            if (member.isOwner()) {
                                return Mono.<Void>error(new BusinessRuleException("CANNOT_REMOVE_OWNER",
                                        "No se puede quitar al dueño del espacio"));
                            }
                            return tx.inTransaction(memberships.remove(workspaceId, target));
                        })
                        .doOnSuccess(done -> log.info("Miembro quitado user={} workspace={} miembro={}",
                                actor.value(), workspaceId.value(), target.value())));
    }

    private static NotFoundException memberNotFound() {
        return new NotFoundException("MEMBER_NOT_FOUND", "Esa persona no es miembro del espacio");
    }
}
