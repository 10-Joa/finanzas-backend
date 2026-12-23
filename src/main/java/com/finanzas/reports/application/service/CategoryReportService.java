package com.finanzas.reports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettings;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.reports.application.port.in.GetCategoryReportQuery;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.CategoryReport;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class CategoryReportService implements GetCategoryReportQuery {

    private static final String AVERAGE = "avg6m";

    private final WorkspaceSettingsProvider settings;
    private final ReportQueryPort reports;
    private final Clock clock;

    CategoryReportService(WorkspaceSettingsProvider settings, ReportQueryPort reports, Clock clock) {
        this.settings = settings;
        this.reports = reports;
        this.clock = clock;
    }

    @Override
    public Mono<CategoryReport> byCategory(WorkspaceAccess access, LocalDate from, LocalDate to, String compare) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            if (compare != null && !compare.equals(AVERAGE)) {
                throw new ValidationException("compare", "Valor permitido: " + AVERAGE);
            }
            return space(access).flatMap(ws -> {
                DateRange range = range(from, to, ws);
                return reports.expensesByCategory(access.workspaceId(), range, ws.cardCriterion()).collectList()
                        .flatMap(totals -> compare == null ? Mono.just(CategoryReport.of(totals))
                                : reports.expensesByCategory(access.workspaceId(), before(range), ws.cardCriterion()).collectList()
                                        .map(previous -> CategoryReport.compared(totals, previous,
                                                ws.baseCurrency().getDefaultFractionDigits())));
            });
        });
    }

    @Override
    public Mono<CategoryReport> cardPurchases(WorkspaceAccess access, LocalDate from, LocalDate to) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return space(access).flatMap(ws -> reports.cardPurchasesByCategory(access.workspaceId(), range(from, to, ws))
                    .collectList().map(CategoryReport::of));
        });
    }

    private Mono<WorkspaceSettings> space(WorkspaceAccess access) {
        return settings.find(access.workspaceId()).switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")));
    }

    private DateRange range(LocalDate from, LocalDate to, WorkspaceSettings ws) {
        return ReportDates.month(from, to, clock.instant().atZone(ws.timezone()).toLocalDate());
    }

    private static DateRange before(DateRange range) {
        return new DateRange(range.from().minusMonths(CategoryReport.AVERAGE_MONTHS), range.from().minusDays(1));
    }
}
