package com.finanzas.reports.support;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;

/** Devuelve lo que se le carga y recuerda con qué se le llamó. Los totales reales se prueban contra PostgreSQL. */
public class FakeReportQuery implements ReportQueryPort {

    public final List<PeriodTotals> totals = new ArrayList<>();
    public final List<ReportTransaction> transactions = new ArrayList<>();
    public WorkspaceId workspaceId;
    public DateRange range;
    public UUID accountId;
    public CardCriterion criterion;

    @Override
    public Flux<PeriodTotals> totalsByWeek(WorkspaceId workspaceId, DateRange weeks, CardCriterion criterion) {
        return record(workspaceId, weeks, null, criterion);
    }

    @Override
    public Flux<PeriodTotals> totalsByMonth(WorkspaceId workspaceId, DateRange range, UUID accountId, CardCriterion criterion) {
        return record(workspaceId, range, accountId, criterion);
    }

    @Override
    public Flux<ReportTransaction> transactions(WorkspaceId workspaceId, DateRange range) {
        return Flux.fromIterable(transactions);
    }

    private Flux<PeriodTotals> record(WorkspaceId workspaceId, DateRange range, UUID accountId, CardCriterion criterion) {
        this.workspaceId = workspaceId;
        this.range = range;
        this.accountId = accountId;
        this.criterion = criterion;
        return Flux.fromIterable(totals);
    }
}
