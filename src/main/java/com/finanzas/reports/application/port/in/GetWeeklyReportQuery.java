package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.WeeklyReport;
import reactor.core.publisher.Mono;

/** Un mes visto por semanas y por días. Rol mínimo: VIEWER. */
public interface GetWeeklyReportQuery {

    /** @param month mes en formato {@code YYYY-MM}; llega como texto para que un valor inválido responda VALIDATION_ERROR */
    Mono<WeeklyReport> weekly(WorkspaceAccess access, String month);
}
