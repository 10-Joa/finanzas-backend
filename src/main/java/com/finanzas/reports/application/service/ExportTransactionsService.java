package com.finanzas.reports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.reports.application.port.in.ExportTransactionsQuery;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.TransactionExport;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class ExportTransactionsService implements ExportTransactionsQuery {

    private final WorkspaceSettingsProvider settings;
    private final ReportQueryPort reports;
    private final Clock clock;

    ExportTransactionsService(WorkspaceSettingsProvider settings, ReportQueryPort reports, Clock clock) {
        this.settings = settings;
        this.reports = reports;
        this.clock = clock;
    }

    @Override
    public Mono<TransactionExport> export(WorkspaceAccess access, LocalDate from, LocalDate to) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return settings.find(access.workspaceId())
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .zipWith(RequestLanguage.current(), (ws, language) -> {
                        DateRange range = ReportDates.month(from, to, clock.instant().atZone(ws.timezone()).toLocalDate());
                        return new TransactionExport(range, language, reports.export(access.workspaceId(), range, language));
                    });
        });
    }
}
