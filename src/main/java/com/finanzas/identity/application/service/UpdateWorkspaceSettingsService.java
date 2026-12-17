package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.UpdateWorkspaceSettingsUseCase;
import com.finanzas.identity.application.port.in.WorkspaceView;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.ModuleName;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class UpdateWorkspaceSettingsService implements UpdateWorkspaceSettingsUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateWorkspaceSettingsService.class);

    private final WorkspaceAccessService access;
    private final WorkspaceRepository workspaces;
    private final TransactionRunner tx;

    UpdateWorkspaceSettingsService(WorkspaceAccessService access, WorkspaceRepository workspaces, TransactionRunner tx) {
        this.access = access;
        this.workspaces = workspaces;
        this.tx = tx;
    }

    /** Primero se comprueba el permiso (NOT_A_MEMBER / ROLE_INSUFFICIENT) y después se valida lo enviado. */
    @Override
    public Mono<WorkspaceView> update(UserId userId, WorkspaceId workspaceId, UpdateSettingsCommand command) {
        return access.require(userId, workspaceId, Role.OWNER).flatMap(owner -> {
            Currency currency = WorkspaceInputs.currency(command.baseCurrency());
            ZoneId zone = WorkspaceInputs.zone(command.timezone());
            WeekStart weekStart = WorkspaceInputs.weekStart(command.weekStartsOn());
            CardAccountingMode mode = WorkspaceInputs.cardMode(command.cardAccountingMode());
            Set<ModuleName> modules = WorkspaceInputs.modules(command.enabledModules());
            Mono<WorkspaceView> action = workspaces.findById(workspaceId)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .flatMap(current -> workspaces.update(
                            current.withSettings(command.name(), currency, zone, weekStart, mode, modules)))
                    .map(updated -> new WorkspaceView(updated, Role.OWNER));
            return tx.inTransaction(action).doOnSuccess(view ->
                    log.info("Ajustes del espacio actualizados user={} workspace={}", userId.value(), workspaceId.value()));
        });
    }
}
