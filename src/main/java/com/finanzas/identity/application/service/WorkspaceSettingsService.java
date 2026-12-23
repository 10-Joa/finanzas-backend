package com.finanzas.identity.application.service;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.CardAccountingMode;
import com.finanzas.identity.domain.WeekStart;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.DayOfWeek;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class WorkspaceSettingsService implements WorkspaceSettingsProvider {

    private final WorkspaceRepository workspaces;

    WorkspaceSettingsService(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public Mono<WorkspaceSettings> find(WorkspaceId workspaceId) {
        return workspaces.findById(workspaceId)
                .map(workspace -> new WorkspaceSettings(workspace.id(), workspace.baseCurrency(), workspace.timezone(),
                        weekStart(workspace.weekStartsOn()), criterion(workspace.cardAccountingMode())));
    }

    private static DayOfWeek weekStart(WeekStart value) {
        return switch (value) {
            case MONDAY -> DayOfWeek.MONDAY;
            case SUNDAY -> DayOfWeek.SUNDAY;
        };
    }

    private static CardCriterion criterion(CardAccountingMode mode) {
        return switch (mode) {
            case ON_PAYMENT -> CardCriterion.ON_PAYMENT;
            case ON_PURCHASE -> CardCriterion.ON_PURCHASE;
        };
    }
}
