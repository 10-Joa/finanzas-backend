package com.finanzas.reports.adapter.in.web.mapper;

import com.finanzas.reports.adapter.in.web.dto.CategoryReportResponse;
import com.finanzas.reports.adapter.in.web.dto.CommitmentsReportResponse;
import com.finanzas.reports.adapter.in.web.dto.MonthlyReportResponse;
import com.finanzas.reports.adapter.in.web.dto.NetSavingsReportResponse;
import com.finanzas.reports.adapter.in.web.dto.ReportTransactionResponse;
import com.finanzas.reports.adapter.in.web.dto.WeeklyReportResponse;
import com.finanzas.reports.application.readmodel.CategoryReport;
import com.finanzas.reports.application.readmodel.CommitmentsReport;
import com.finanzas.reports.application.readmodel.MonthlyReport;
import com.finanzas.reports.application.readmodel.NetSavingsReport;
import com.finanzas.reports.application.readmodel.ReportTransaction;
import com.finanzas.reports.application.readmodel.WeeklyReport;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.web.Translations;
import java.time.YearMonth;

/** Convierte los modelos de lectura en las respuestas del contrato. */
public final class ReportWebMapper {

    private ReportWebMapper() {
    }

    public static WeeklyReportResponse toResponse(WeeklyReport report) {
        return new WeeklyReportResponse(
                report.weeks().stream()
                        .map(w -> new WeeklyReportResponse.Week(w.start(), w.income(), w.expense(), w.net())).toList(),
                report.days().stream()
                        .map(d -> new WeeklyReportResponse.Day(d.date(),
                                d.transactions().stream().map(ReportWebMapper::toResponse).toList())).toList());
    }

    public static MonthlyReportResponse toResponse(MonthlyReport report) {
        return new MonthlyReportResponse(
                report.months().stream()
                        .map(m -> new MonthlyReportResponse.Month(YearMonth.from(m.start()).toString(), m.income(), m.expense(),
                                m.net(), MonthlyReport.savingsRate(m))).toList(),
                report.averageIncome(), report.averageExpense());
    }

    /** La fila del pago de tarjetas la nombra el servidor; las demás, la persona. */
    public static CategoryReportResponse toResponse(CategoryReport report, Language language) {
        return new CategoryReportResponse(report.rows().stream()
                .map(r -> new CategoryReportResponse.Row(r.categoryId(), r.categoryId() == null ? Translations.to(language, r.name()) : r.name(),
                        r.amount(), r.average(), r.variationPct())).toList());
    }

    public static NetSavingsReportResponse toResponse(NetSavingsReport report) {
        return new NetSavingsReportResponse(
                report.months().stream()
                        .map(m -> new NetSavingsReportResponse.Month(YearMonth.from(m.start()).toString(), m.net())).toList(),
                report.average(), report.savingsRate());
    }

    public static CommitmentsReportResponse toResponse(CommitmentsReport report) {
        return new CommitmentsReportResponse(report.months().stream()
                .map(m -> new CommitmentsReportResponse.Month(YearMonth.from(m.start()).toString(), m.installments(),
                        m.plannedPayments(), m.recurring(), m.total())).toList());
    }

    private static ReportTransactionResponse toResponse(ReportTransaction t) {
        return new ReportTransactionResponse(t.id(), t.date(), t.type(), t.status(), t.amount(), t.currency(), t.accountId(),
                t.toAccountId(), t.toAmount(), t.exchangeRate(), t.amountBase(), t.categoryId(), t.note(), t.projectId(),
                t.projectItemId(), t.createdBy(), t.createdAt(), t.version());
    }
}
