package com.finanzas.reports.application.readmodel;

import com.finanzas.shared.domain.DateRange;
import com.finanzas.shared.domain.Language;
import reactor.core.publisher.Flux;

/** Los movimientos de un rango, en el idioma de la petición. {@code rows} se lee de la base de datos a medida que se envía. */
public record TransactionExport(DateRange range, Language language, Flux<ExportedTransaction> rows) {
}
