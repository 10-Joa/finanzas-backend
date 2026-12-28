package com.finanzas.reports.support;

import com.finanzas.identity.api.CardCriterion;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.CategoryTotal;
import com.finanzas.reports.application.readmodel.CommitmentTotal;
import com.finanzas.reports.application.readmodel.ExportedTransaction;
import com.finanzas.reports.application.readmodel.PeriodTotals;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Devuelve lo que se le carga y recuerda con qué se le llamó. Los totales reales se prueban contra PostgreSQL. */
public class FakeReportQuery implements ReportQueryPort {

    public final List<PeriodTotals> totals = new ArrayList<>();
    public final List<ReportTransaction> transactions = new ArrayList<>();
    public final List<CategoryTotal> categories = new ArrayList<>();
    public final List<CategoryTotal> previous = new ArrayList<>();
    public final List<CommitmentTotal> commitments = new ArrayList<>();
    public final Map<String, BigDecimal> rates = new HashMap<>();
    /** Los rangos con que se pidió el gasto por categoría: el consultado y, al comparar, el anterior. */
    public final List<DateRange> ranges = new ArrayList<>();
    public LocalDate ratesOn;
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

    @Override
    public Flux<CategoryTotal> expensesByCategory(WorkspaceId workspaceId, DateRange range, CardCriterion criterion) {
        this.workspaceId = workspaceId;
        this.criterion = criterion;
        ranges.add(range);
        return Flux.fromIterable(ranges.size() == 1 ? categories : previous);
    }

    @Override
    public Flux<CategoryTotal> cardPurchasesByCategory(WorkspaceId workspaceId, DateRange range) {
        this.range = range;
        return Flux.fromIterable(categories);
    }

    @Override
    public Flux<CommitmentTotal> commitments(WorkspaceId workspaceId, DateRange months) {
        this.range = months;
        return Flux.fromIterable(commitments);
    }

    @Override
    public Mono<Map<String, BigDecimal>> ratesTo(WorkspaceId workspaceId, Currency base, LocalDate on) {
        this.ratesOn = on;
        return Mono.just(rates);
    }

    @Override
    public Flux<ExportedTransaction> export(WorkspaceId workspaceId, DateRange range, Language language) {
        return Flux.empty();
    }

    private Flux<PeriodTotals> record(WorkspaceId workspaceId, DateRange range, UUID accountId, CardCriterion criterion) {
        this.workspaceId = workspaceId;
        this.range = range;
        this.accountId = accountId;
        this.criterion = criterion;
        return Flux.fromIterable(totals);
    }
}
