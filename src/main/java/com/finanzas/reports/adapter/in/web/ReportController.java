package com.finanzas.reports.adapter.in.web;
import com.finanzas.identity.api.VerifiedEmail;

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
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.Turns;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.web.CurrentWorkspace;
import com.finanzas.shared.web.Downloads;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.core.io.buffer.DataBuffer;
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
    private static final long MAX_CSV_BYTES = 100L * 1024 * 1024;
    private static final int MAX_EXPORTS = 20;

    private final GetWeeklyReportQuery weekly;
    private final GetMonthlyReportQuery monthly;
    private final GetCategoryReportQuery categories;
    private final GetNetSavingsQuery netSavings;
    private final GetCommitmentsQuery commitments;
    private final ExportTransactionsQuery export;
    private final VerifiedEmail verified;
    private final RequestLimiter exports;
    /** Cada una ocupa una conexión a la base mientras se escribe. */
    private final Turns exporting = new Turns(2, 1, "Hay varias descargas en curso. Prueba en unos segundos");

    ReportController(GetWeeklyReportQuery weekly, GetMonthlyReportQuery monthly, GetCategoryReportQuery categories,
                     GetNetSavingsQuery netSavings, GetCommitmentsQuery commitments, ExportTransactionsQuery export, Clock clock,
                     VerifiedEmail verified) {
        this.weekly = weekly;
        this.monthly = monthly;
        this.categories = categories;
        this.netSavings = netSavings;
        this.commitments = commitments;
        this.export = export;
        this.verified = verified;
        this.exports = new RequestLimiter(clock, MAX_EXPORTS, Duration.ofMinutes(10));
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

    /** Primero se escribe en disco: un rango largo no se carga entero en memoria y quien lo recibe despacio no retiene la base. */
    @GetMapping("/export.csv")
    Mono<ResponseEntity<Flux<DataBuffer>>> export(@CurrentWorkspace WorkspaceAccess access,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return verified.toDownload(access.userId()).then(Mono.defer(() -> csv(access, from, to)));
    }

    private Mono<ResponseEntity<Flux<DataBuffer>>> csv(WorkspaceAccess access, LocalDate from, LocalDate to) {
        String person = access.userId().value().toString();
        exports.use(person).ifPresent(wait -> {
            throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                    "Demasiadas descargas seguidas. Espera un momento antes de volver a intentar", Math.max(1, wait.toSeconds()));
        });
        return exporting.with(person, export.export(access, from, to).flatMap(file -> Downloads.write(
                file.rows().map(row -> TransactionCsv.line(row, file.language())).startWith(TransactionCsv.header(file.language())),
                MAX_CSV_BYTES, ReportController::tooLarge).map(csv -> ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.language().pick("movimientos", "transactions") + "_"
                        + file.range().from() + "_"
                        + file.range().to() + ".csv\"")
                .contentLength(csv.size())
                .body(csv.content()))));
    }

    private static BusinessRuleException tooLarge() {
        return new BusinessRuleException("FILE_TOO_LARGE", "Son demasiados movimientos para un solo archivo. Elige menos meses");
    }
}
