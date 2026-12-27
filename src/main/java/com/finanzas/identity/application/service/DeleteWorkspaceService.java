package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.DeleteWorkspaceUseCase;
import com.finanzas.identity.application.port.in.ManageMembersUseCase;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** El dueño conserva siempre otro espacio, suyo o compartido: sin ninguno, la app no tendría qué mostrarle. */
@Service
class DeleteWorkspaceService implements DeleteWorkspaceUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteWorkspaceService.class);

    private final WorkspaceAccessService access;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final WorkspaceRepository workspaces;
    private final InvitationRepository invitations;
    private final AccountDeletionRepository deletions;
    private final ManageMembersUseCase members;
    private final PasswordConfirmation passwords;
    private final SpaceHandover handover;
    private final TransactionRunner tx;
    private final IdentityProperties properties;
    private final Clock clock;

    DeleteWorkspaceService(WorkspaceAccessService access, UserRepository users, MembershipRepository memberships, WorkspaceRepository workspaces,
                           InvitationRepository invitations, AccountDeletionRepository deletions, ManageMembersUseCase members,
                           PasswordConfirmation passwords, SpaceHandover handover, TransactionRunner tx, IdentityProperties properties, Clock clock) {
        this.access = access;
        this.users = users;
        this.memberships = memberships;
        this.workspaces = workspaces;
        this.invitations = invitations;
        this.deletions = deletions;
        this.members = members;
        this.passwords = passwords;
        this.handover = handover;
        this.tx = tx;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Mono<WorkspaceView> request(UserId owner, WorkspaceId workspaceId, String password) {
        return access.require(owner, workspaceId, Role.OWNER)
                .then(Mono.defer(() -> passwords.confirm(owner, password)))
                .then(Mono.defer(() -> tx.inTransaction(schedule(owner, workspaceId))))
                .then(Mono.defer(() -> view(workspaceId)))
                .doOnSuccess(done -> log.info("Eliminación de espacio programada user={} workspace={}", owner.value(), workspaceId.value()));
    }

    /** Dentro de una transacción, con la contraseña ya comprobada. */
    Mono<Void> schedule(UserId owner, WorkspaceId workspaceId) {
        return reserve(owner, workspaceId).flatMap(space -> space.isBeingDeleted()
                ? Mono.empty()   // la fecha no se mueve
                : handover.requireAnother(owner, workspaceId)
                        .then(Mono.defer(() -> invitations.revokeAll(workspaceId, clock.instant())))
                        .then(Mono.defer(() -> deletions.scheduleWorkspace(workspaceId, clock.instant().plus(properties.deletionGrace())))))
                .then();
    }

    @Override
    public Mono<WorkspaceView> cancel(UserId owner, WorkspaceId workspaceId) {
        return access.require(owner, workspaceId, Role.OWNER)
                .then(Mono.defer(() -> deletions.cancelWorkspace(workspaceId)))
                .then(Mono.defer(() -> view(workspaceId)))
                .doOnSuccess(done -> log.info("Eliminación de espacio cancelada user={} workspace={}", owner.value(), workspaceId.value()));
    }

    @Override
    public Mono<Void> transfer(UserId owner, WorkspaceId workspaceId, String password, UUID newOwnerId) {
        if (newOwnerId == null || newOwnerId.equals(owner.value())) {
            return Mono.error(new ValidationException("newOwnerId", "Elige a otra persona del espacio"));
        }
        return access.require(owner, workspaceId, Role.OWNER)
                .then(Mono.defer(() -> passwords.confirm(owner, password)))
                .flatMap(user -> tx.inTransaction(reserve(owner, workspaceId)
                        .then(Mono.defer(() -> handover.requireAnother(owner, workspaceId)))
                        .then(Mono.defer(() -> memberships.findMember(workspaceId, new UserId(newOwnerId))))
                        .switchIfEmpty(Mono.error(() -> new NotFoundException("MEMBER_NOT_FOUND", "Esa persona no es miembro del espacio")))
                        .flatMap(SpaceHandover::staying)
                        .flatMap(heir -> deletions.forgetWorkspace(workspaceId)
                                .then(Mono.defer(() -> invitations.revokeForOwner(workspaceId, clock.instant())))
                                .then(Mono.defer(() -> handover.handOver(workspaceId, owner, user.name(), heir))))))
                .doOnSuccess(done -> log.info("Espacio traspasado user={} workspace={} nuevo={}", owner.value(), workspaceId.value(), newOwnerId));
    }

    @Override
    public Mono<Void> leave(UserId member, WorkspaceId workspaceId, String password) {
        return access.require(member, workspaceId, Role.VIEWER)
                .then(Mono.defer(() -> passwords.confirm(member, password)))
                .then(Mono.defer(() -> members.remove(member, workspaceId, member)));
    }

    @Override
    public Mono<Long> eraseDue() {
        return Flux.defer(() -> deletions.findDueWorkspaces(clock.instant()))
                .concatMap(id -> deletions.deleteWorkspaceIfDue(id, clock.instant())
                        .filter(deleted -> deleted)
                        .doOnNext(deleted -> log.info("Espacio eliminado workspace={}", id.value()))
                        .onErrorResume(error -> {
                            log.error("No se pudo eliminar el espacio workspace={}", id.value(), error);
                            return Mono.empty();
                        }))
                .count();
    }

    /** Reserva a la persona: dos peticiones a la vez no la dejan sin espacios, ni entra nadie mientras tanto. */
    private Mono<Workspace> reserve(UserId owner, WorkspaceId workspaceId) {
        return users.findByIdForUpdate(owner).then(Mono.defer(() -> access.require(owner, workspaceId, Role.OWNER)))
                .then(Mono.defer(() -> workspaces.findById(workspaceId)));
    }

    private Mono<WorkspaceView> view(WorkspaceId workspaceId) {
        return workspaces.findById(workspaceId).map(space -> new WorkspaceView(space, Role.OWNER));
    }
}
