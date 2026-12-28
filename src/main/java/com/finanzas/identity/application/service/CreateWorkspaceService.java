package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.CreateWorkspaceUseCase;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Currency;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class CreateWorkspaceService implements CreateWorkspaceUseCase {

    private static final Logger log = LoggerFactory.getLogger(CreateWorkspaceService.class);

    private final WorkspaceRepository workspaces;
    private final MembershipRepository memberships;
    private final TransactionRunner tx;
    private final DomainEventPublisher events;
    private final Clock clock;

    CreateWorkspaceService(WorkspaceRepository workspaces, MembershipRepository memberships, TransactionRunner tx,
                           DomainEventPublisher events, Clock clock) {
        this.workspaces = workspaces;
        this.memberships = memberships;
        this.tx = tx;
        this.events = events;
        this.clock = clock;
    }

    static void requireRoom(long owned, int max) {
        if (owned >= max) {
            throw new BusinessRuleException("TOO_MANY_WORKSPACES",
                    "Ya tienes " + Workspace.MAX_OWNED + " espacios propios, contando los que están por eliminarse. Es el máximo");
        }
    }

    @Override
    public Mono<WorkspaceView> create(UserId userId, CreateWorkspaceCommand command) {
        return Mono.defer(() -> {
            Currency currency = WorkspaceInputs.currency(
                    WorkspaceInputs.required(command.baseCurrency(), "baseCurrency", "La moneda base es obligatoria"));
            ZoneId zone = WorkspaceInputs.zone(
                    WorkspaceInputs.required(command.timezone(), "timezone", "La zona horaria es obligatoria"));
            Workspace workspace = Workspace.create(command.name(), currency, zone,
                    WorkspaceInputs.weekStart(command.weekStartsOn()),
                    WorkspaceInputs.cardMode(command.cardAccountingMode()),
                    WorkspaceInputs.modules(command.enabledModules()));
            Mono<WorkspaceView> action = workspaces.countOwnedForUpdate(userId).doOnNext(owned -> requireRoom(owned, Workspace.MAX_OWNED))
                    .then(Mono.defer(() -> workspaces.save(workspace)))
                    .then(memberships.save(new Membership(userId, workspace.id(), Role.OWNER)))
                    .thenReturn(new WorkspaceView(workspace, Role.OWNER));
            // El evento sale después de confirmar la transacción: quien lo escucha ya encuentra el espacio en la base.
            return tx.inTransaction(action).doOnSuccess(view -> {
                log.info("Espacio creado user={} workspace={} moneda={}", userId.value(), workspace.id().value(),
                        workspace.baseCurrency().getCurrencyCode());
                WorkspaceEvents.created(events, clock, workspace, userId);
            });
        });
    }
}
