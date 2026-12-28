package com.finanzas.reports.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.adapter.in.web.dto.CategoryReportResponse;
import com.finanzas.reports.adapter.in.web.dto.CommitmentsReportResponse;
import com.finanzas.reports.adapter.in.web.dto.MonthlyReportResponse;
import com.finanzas.reports.adapter.in.web.dto.NetSavingsReportResponse;
import com.finanzas.reports.adapter.in.web.dto.WeeklyReportResponse;
import com.finanzas.reports.adapter.in.web.mapper.ReportWebMapper;
import com.finanzas.reports.adapter.in.web.mapper.TransactionCsv;
import com.finanzas.reports.application.port.in.ExportTransactionsQuery;
import com.finanzas.reports.application.port.in.GetCategoryReportQuery;
import com.finanzas.reports.application.port.in.GetCommitmentsQuery;
import com.finanzas.reports.application.port.in.GetMonthlyReportQuery;
import com.finanzas.reports.application.port.in.GetNetSavingsQuery;
import com.finanzas.reports.application.port.in.GetWeeklyReportQuery;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.web.CurrentWorkspace;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de los reportes (solo lectura). El rol mínimo, VIEWER, lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/reports")
class ReportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private static final int ROWS_PER_PART = 200;

    private final GetWeeklyReportQuery weekly;
    private final GetMonthlyReportQuery monthly;
    private final GetCategoryReportQuery categories;
    private final GetNetSavingsQuery netSavings;
    private final GetCommitmentsQuery commitments;
    private final ExportTransactionsQuery export;

    ReportController(GetWeeklyReportQuery weekly, GetMonthlyReportQuery monthly, GetCategoryReportQuery categories,
                     GetNetSavingsQuery netSavings, GetCommitmentsQuery commitments, ExportTransactionsQuery export) {
        this.weekly = weekly;
        this.monthly = monthly;
        this.categories = categories;
        this.netSavings = netSavings;
        this.commitments = commitments;
        this.export = export;
    }

    /** {@code month} es obligatorio, pero lo comprueba el caso de uso para responder VALIDATION_ERROR con el campo. */
    @GetMapping("/weekly")
    Mono<WeeklyReportResponse> weekly(@CurrentWorkspace WorkspaceAccess access, @RequestParam(required = false) String month) {
        return weekly.weekly(access, month).map(ReportWebMapper::toResponse);
    }

    @GetMapping("/monthly")
    Mono<MonthlyReportResponse> monthly(@CurrentWorkspace WorkspaceAccess access,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(required = false) UUID accountId) {
        return monthly.monthly(access, from, to, accountId).map(ReportWebMapper::toResponse);
    }

    @GetMapping("/by-category")
    Mono<CategoryReportResponse> byCategory(@CurrentWorkspace WorkspaceAccess access,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                            @RequestParam(required = false) String compare) {
        return categories.byCategory(access, from, to, compare).zipWith(RequestLanguage.current(), ReportWebMapper::toResponse);
    }

    @GetMapping("/card-purchases-by-category")
    Mono<CategoryReportResponse> cardPurchases(@CurrentWorkspace WorkspaceAccess access,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return categories.cardPurchases(access, from, to).zipWith(RequestLanguage.current(), ReportWebMapper::toResponse);
    }

    @GetMapping("/net-savings")
    Mono<NetSavingsReportResponse> netSavings(@CurrentWorkspace WorkspaceAccess access, @RequestParam(defaultValue = "6") int months) {
        return netSavings.netSavings(access, months).map(ReportWebMapper::toResponse);
    }

    @GetMapping("/commitments")
    Mono<CommitmentsReportResponse> commitments(@CurrentWorkspace WorkspaceAccess access, @RequestParam(defaultValue = "3") int months) {
        return commitments.commitments(access, months).map(ReportWebMapper::toResponse);
    }

    /** Se envía por partes, a medida que se lee de la base de datos: un rango largo no se carga entero en memoria. */
    @GetMapping("/export.csv")
    Mono<ResponseEntity<Flux<String>>> export(@CurrentWorkspace WorkspaceAccess access,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return export.export(access, from, to).map(file -> ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.language().pick("movimientos", "transactions") + "_"
                        + file.range().from() + "_"
                        + file.range().to() + ".csv\"")
                .body(file.rows().map(row -> TransactionCsv.line(row, file.language())).buffer(ROWS_PER_PART).map(lines -> String.join("", lines))
                        .startWith(TransactionCsv.header(file.language()))));
    }
}
