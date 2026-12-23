package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.MonthlyReport;
import java.time.LocalDate;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Ingresos contra egresos de cada mes de un rango. Rol mínimo: VIEWER. */
public interface GetMonthlyReportQuery {

    /**
     * Todos los filtros son opcionales. Sin {@code to} llega hasta hoy; sin {@code from} abarca 6 meses contando el de
     * {@code to}.
     */
    Mono<MonthlyReport> monthly(WorkspaceAccess access, LocalDate from, LocalDate to, UUID accountId);
}
