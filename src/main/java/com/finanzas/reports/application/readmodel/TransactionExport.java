package com.finanzas.reports.application.readmodel;

import com.finanzas.shared.domain.DateRange;
import reactor.core.publisher.Flux;

/** Los movimientos de un rango. {@code rows} se lee de la base de datos a medida que se envía. */
public record TransactionExport(DateRange range, Flux<ExportedTransaction> rows) {
}
