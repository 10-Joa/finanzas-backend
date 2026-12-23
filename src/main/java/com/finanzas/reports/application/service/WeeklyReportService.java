package com.finanzas.reports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.reports.application.port.in.GetWeeklyReportQuery;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.reports.application.readmodel.WeeklyReport;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.NotFoundException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class WeeklyReportService implements GetWeeklyReportQuery {

    private final WorkspaceSettingsProvider settings;
    private final ReportQueryPort reports;

    WeeklyReportService(WorkspaceSettingsProvider settings, ReportQueryPort reports) {
        this.settings = settings;
        this.reports = reports;
    }

    /** Las semanas salen completas aunque crucen de mes: así el total de una semana es el mismo se pida desde el mes que se pida. */
    @Override
    public Mono<WeeklyReport> weekly(WorkspaceAccess access, String month) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            YearMonth requested = ReportDates.month(month);
            return settings.find(access.workspaceId())
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .flatMap(ws -> {
                        DateRange range = ReportDates.weeksOf(requested, ws.weekStartsOn());
                        return reports.totalsByWeek(access.workspaceId(), range, ws.cardCriterion()).collectList()
                                .flatMap(totals -> reports.transactions(access.workspaceId(), range).collectList()
                                        .map(transactions -> new WeeklyReport(weeks(range, totals), days(range, transactions))));
                    });
        });
    }

    private static List<PeriodTotals> weeks(DateRange range, List<PeriodTotals> found) {
        Map<LocalDate, PeriodTotals> byStart = new HashMap<>();
        found.forEach(t -> byStart.put(t.start(), t));
        List<PeriodTotals> weeks = new ArrayList<>();
        for (LocalDate start = range.from(); !start.isAfter(range.to()); start = start.plusWeeks(1)) {
            weeks.add(byStart.getOrDefault(start, PeriodTotals.empty(start)));
        }
        return weeks;
    }

    private static List<WeeklyReport.Day> days(DateRange range, List<ReportTransaction> transactions) {
        Map<LocalDate, List<ReportTransaction>> byDate = new HashMap<>();
        transactions.forEach(t -> byDate.computeIfAbsent(t.date(), d -> new ArrayList<>()).add(t));
        List<WeeklyReport.Day> days = new ArrayList<>();
        for (LocalDate date = range.from(); !date.isAfter(range.to()); date = date.plusDays(1)) {
            days.add(new WeeklyReport.Day(date, byDate.getOrDefault(date, List.of())));
        }
        return days;
    }
}
