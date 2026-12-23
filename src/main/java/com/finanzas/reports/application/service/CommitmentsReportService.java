package com.finanzas.reports.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.reports.application.port.in.GetCommitmentsQuery;
import com.finanzas.reports.application.port.out.ReportQueryPort;
import com.finanzas.reports.application.readmodel.CommitmentTotal;
import com.finanzas.reports.application.readmodel.CommitmentsReport;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class CommitmentsReportService implements GetCommitmentsQuery {

    private static final int MAX_MONTHS = 12;

    private final WorkspaceSettingsProvider settings;
    private final ReportQueryPort reports;
    private final Clock clock;

    CommitmentsReportService(WorkspaceSettingsProvider settings, ReportQueryPort reports, Clock clock) {
        this.settings = settings;
        this.reports = reports;
        this.clock = clock;
    }

    @Override
    public Mono<CommitmentsReport> commitments(WorkspaceAccess access, int months) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.VIEWER);
            ReportDates.requireMonths(months, MAX_MONTHS);
            return settings.find(access.workspaceId())
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El espacio")))
                    .flatMap(ws -> {
                        LocalDate today = clock.instant().atZone(ws.timezone()).toLocalDate();
                        DateRange range = new DateRange(today.withDayOfMonth(1),
                                YearMonth.from(today).plusMonths(months - 1L).atEndOfMonth());
                        return reports.commitments(access.workspaceId(), range).collectList()
                                .flatMap(found -> rates(access.workspaceId(), found, ws.baseCurrency(), today)
                                        .map(rates -> report(range, inBase(found, rates, ws.baseCurrency()))));
                    });
        });
    }

    private Mono<Map<String, BigDecimal>> rates(WorkspaceId workspaceId, List<CommitmentTotal> found, Currency base, LocalDate today) {
        return found.stream().allMatch(t -> isBase(t, base)) ? Mono.just(Map.of()) : reports.ratesTo(workspaceId, base, today);
    }

    /** Sin tipo de cambio no se puede sumar: es mejor avisar que mostrar un total al que le falta un pago. */
    private static List<CommitmentTotal> inBase(List<CommitmentTotal> found, Map<String, BigDecimal> rates, Currency base) {
        return found.stream().map(t -> {
            if (isBase(t, base)) {
                return t;
            }
            BigDecimal rate = rates.get(t.currency());
            if (rate == null) {
                throw new BusinessRuleException("EXCHANGE_RATE_REQUIRED", "Tienes pagos en " + t.currency()
                        + ": registra su tipo de cambio a " + base.getCurrencyCode() + " para sumarlos");
            }
            BigDecimal converted = new Money(t.amount(), Currency.getInstance(t.currency())).convertTo(base, rate).amount();
            return new CommitmentTotal(t.month(), t.kind(), null, converted);
        }).toList();
    }

    private static boolean isBase(CommitmentTotal total, Currency base) {
        return total.currency() == null || total.currency().equals(base.getCurrencyCode());
    }

    private static CommitmentsReport report(DateRange range, List<CommitmentTotal> totals) {
        List<CommitmentsReport.Month> months = new ArrayList<>();
        for (LocalDate month = range.from(); !month.isAfter(range.to()); month = month.plusMonths(1)) {
            months.add(new CommitmentsReport.Month(month, sum(totals, month, CommitmentTotal.Kind.INSTALLMENT),
                    sum(totals, month, CommitmentTotal.Kind.PLANNED), sum(totals, month, CommitmentTotal.Kind.RECURRING)));
        }
        return new CommitmentsReport(months);
    }

    private static BigDecimal sum(List<CommitmentTotal> totals, LocalDate month, CommitmentTotal.Kind kind) {
        return totals.stream().filter(t -> t.kind() == kind && t.month().equals(month)).map(CommitmentTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
