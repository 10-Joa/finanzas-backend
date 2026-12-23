package com.finanzas.reports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.reports.application.port.in.GetMonthlyReportQuery;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.MonthlyReport;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class MonthlyReportService implements GetMonthlyReportQuery {

    private final WorkspaceSettingsProvider settings;
    private final ReportQueryPort reports;
    private final Clock clock;

    MonthlyReportService(WorkspaceSettingsProvider settings, ReportQueryPort reports, Clock clock) {
        this.settings = settings;
        this.reports = reports;
        this.clock = clock;
    }

    @Override
    public Mono<MonthlyReport> monthly(WorkspaceAccess access, LocalDate from, LocalDate to, UUID accountId) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            return settings.find(access.workspaceId())
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .flatMap(ws -> {
                        LocalDate today = clock.instant().atZone(ws.timezone()).toLocalDate();
                        DateRange range = ReportDates.months(from, to, today);
                        return reports.totalsByMonth(access.workspaceId(), range, accountId, ws.cardCriterion()).collectList()
                                .map(totals -> MonthlyReport.of(months(range, totals), ws.baseCurrency().getDefaultFractionDigits()));
                    });
        });
    }

    private static List<PeriodTotals> months(DateRange range, List<PeriodTotals> found) {
        Map<LocalDate, PeriodTotals> byStart = new HashMap<>();
        found.forEach(t -> byStart.put(t.start(), t));
        List<PeriodTotals> months = new ArrayList<>();
        for (LocalDate month = range.from().withDayOfMonth(1); !month.isAfter(range.to()); month = month.plusMonths(1)) {
            months.add(byStart.getOrDefault(month, PeriodTotals.empty(month)));
        }
        return months;
    }
}
