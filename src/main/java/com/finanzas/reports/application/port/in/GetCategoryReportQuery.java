package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.CategoryReport;
import java.time.LocalDate;
import reactor.core.publisher.Mono;

/** Gasto por categoría. Sin fechas, el mes en curso. Rol mínimo: VIEWER. */
public interface GetCategoryReportQuery {

    /** Con el criterio de tarjetas del espacio. {@code compare}: {@code avg6m} o null (sin comparar). */
    Mono<CategoryReport> byCategory(WorkspaceAccess access, LocalDate from, LocalDate to, String compare);

    /** Solo las compras hechas con tarjeta de crédito, sea cual sea el criterio. */
    Mono<CategoryReport> cardPurchases(WorkspaceAccess access, LocalDate from, LocalDate to);
}
