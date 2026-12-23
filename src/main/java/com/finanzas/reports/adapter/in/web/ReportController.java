package com.finanzas.reports.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.adapter.in.web.dto.MonthlyReportResponse;
import com.finanzas.reports.adapter.in.web.dto.WeeklyReportResponse;
import com.finanzas.reports.adapter.in.web.mapper.ReportWebMapper;
import com.finanzas.reports.application.port.in.GetMonthlyReportQuery;
import com.finanzas.reports.application.port.in.GetWeeklyReportQuery;
import com.finanzas.shared.web.CurrentWorkspace;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de los reportes (solo lectura). El rol mínimo, VIEWER, lo exige cada caso de uso. */
@RestController
@RequestMapping("/api/v1/reports")
class ReportController {

    private final GetWeeklyReportQuery weekly;
    private final GetMonthlyReportQuery monthly;

    ReportController(GetWeeklyReportQuery weekly, GetMonthlyReportQuery monthly) {
        this.weekly = weekly;
        this.monthly = monthly;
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
}
