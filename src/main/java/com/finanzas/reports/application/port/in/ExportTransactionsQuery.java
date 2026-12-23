package com.finanzas.reports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.reports.application.readmodel.TransactionExport;
import java.time.LocalDate;
import reactor.core.publisher.Mono;

/** Los movimientos de un rango, para descargarlos. Rol mínimo: VIEWER. */
public interface ExportTransactionsQuery {

    /** Sin fechas, el mes en curso. Los errores de permisos y de fechas llegan antes de empezar a leer. */
    Mono<TransactionExport> export(WorkspaceAccess access, LocalDate from, LocalDate to);
}
