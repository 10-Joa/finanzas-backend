package com.finanzas.imports.application.port.out;

import com.finanzas.imports.domain.ImportBatch;
import com.finanzas.imports.domain.ImportRow;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Toda consulta de una petición lleva el espacio. */
public interface ImportRepository {

    Mono<Void> save(ImportBatch batch, List<ImportRow> rows);

    Mono<ImportBatch> findById(WorkspaceId workspaceId, UUID id);

    /** La bloquea hasta el fin de la transacción: dos confirmaciones a la vez no importan dos veces. */
    Mono<ImportBatch> findByIdForUpdate(WorkspaceId workspaceId, UUID id);

    Flux<ImportRow> findRows(WorkspaceId workspaceId, UUID batchId);

    Mono<Void> updateStatus(ImportBatch batch);

    /** Guarda el estado, el error y el movimiento de esas filas. */
    Mono<Void> updateRows(ImportBatch batch, List<ImportRow> rows);

    /** Si ese movimiento lo creó un lote que después se deshizo. */
    Mono<Boolean> createdByUndone(WorkspaceId workspaceId, UUID transactionId);

    /** De todos los espacios: los que siguen sin confirmar desde antes de {@code before}. */
    Mono<Long> deleteUnconfirmed(Instant before);
}
