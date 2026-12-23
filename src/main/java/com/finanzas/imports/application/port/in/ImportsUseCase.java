package com.finanzas.imports.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.imports.domain.ImportBatch;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Importar movimientos desde un archivo: subir y analizar, previsualizar, confirmar y deshacer. */
public interface ImportsUseCase {

    /** Analiza el archivo y guarda el lote, sin crear movimientos. Rol mínimo: EDITOR. */
    Mono<ImportBatch> upload(WorkspaceAccess access, Mono<UploadedFile> file);

    /** Rol mínimo: VIEWER. */
    Mono<ImportPreview> preview(WorkspaceAccess access, UUID batchId);

    /** Crea los movimientos de las filas que siguen estando bien. Rol mínimo: EDITOR. */
    Mono<ImportBatch> confirm(WorkspaceAccess access, UUID batchId);

    /** Borra los movimientos que creó; si no se había confirmado, solo lo descarta. Rol mínimo: EDITOR. */
    Mono<Void> undo(WorkspaceAccess access, UUID batchId);
}
