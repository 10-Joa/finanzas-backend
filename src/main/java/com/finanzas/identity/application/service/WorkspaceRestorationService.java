package com.finanzas.identity.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRestoration;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class WorkspaceRestorationService implements WorkspaceRestoration {

    private final WorkspaceAccessService access;
    private final PasswordConfirmation passwords;
    private final DeleteWorkspaceService deletion;
    private final WorkspaceRepository workspaces;
    private final MembershipRepository memberships;
    private final TransactionRunner tx;
    private final DomainEventPublisher events;
    private final Clock clock;

    WorkspaceRestorationService(WorkspaceAccessService access, PasswordConfirmation passwords, DeleteWorkspaceService deletion,
                                WorkspaceRepository workspaces, MembershipRepository memberships, TransactionRunner tx,
                                DomainEventPublisher events, Clock clock) {
        this.access = access;
        this.passwords = passwords;
        this.deletion = deletion;
        this.workspaces = workspaces;
        this.memberships = memberships;
        this.tx = tx;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Mono<Void> confirmReplacement(UserId owner, WorkspaceId replaced, String password) {
        return access.require(owner, replaced, Role.OWNER)
                .then(Mono.defer(() -> passwords.confirm(owner, password)))
                .then();
    }

    @Override
    public Mono<RestoredWorkspace> create(UserId owner, Map<?, ?> settings, String name, boolean replaces) {
        return Mono.defer(() -> {
            Workspace space = Workspace.create(name == null ? text(settings, "name") : name,
                    WorkspaceInputs.currency(WorkspaceInputs.required(text(settings, "baseCurrency"), "baseCurrency", "La copia no trae la moneda")),
                    WorkspaceInputs.zone(WorkspaceInputs.required(text(settings, "timezone"), "timezone", "La copia no trae la zona horaria")),
                    WorkspaceInputs.weekStart(text(settings, "weekStartsOn")),
                    WorkspaceInputs.cardMode(text(settings, "cardAccountingMode")),
                    WorkspaceInputs.modules(modules(settings.get("enabledModules"))));
            return workspaces.countOwnedForUpdate(owner)
                    .doOnNext(owned -> CreateWorkspaceService.requireRoom(owned, replaces ? Workspace.MAX_OWNED + 1 : Workspace.MAX_OWNED))
                    .then(Mono.defer(() -> workspaces.save(space)))
                    .then(Mono.defer(() -> memberships.save(new Membership(owner, space.id(), Role.OWNER))))
                    .then(Mono.defer(() -> tx.afterCommit(() -> WorkspaceEvents.created(events, clock, space, owner))))
                    .thenReturn(new RestoredWorkspace(new WorkspaceAccess(space.id(), owner, WorkspaceRole.OWNER), space.name()));
        });
    }

    @Override
    public Mono<Void> retire(UserId owner, WorkspaceId replaced) {
        return deletion.schedule(owner, replaced);
    }

    private static String text(Map<?, ?> settings, String field) {
        Object value = settings.get(field);
        if (value != null && !(value instanceof String)) {
            throw new ValidationException(field, "La copia trae un ajuste que no es válido");
        }
        return (String) value;
    }

    private static List<String> modules(Object value) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof List<?> list) || !list.stream().allMatch(String.class::isInstance)) {
            throw new ValidationException("enabledModules", "La copia trae un ajuste que no es válido");
        }
        return list.stream().map(String.class::cast).toList();
    }
}
