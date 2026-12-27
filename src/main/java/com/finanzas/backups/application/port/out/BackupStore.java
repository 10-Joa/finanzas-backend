package com.finanzas.backups.application.port.out;

import com.finanzas.backups.domain.BackupTable;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Las filas de un espacio, tal como están en la base. Se usa dentro de una transacción. */
public interface BackupStore {

    /** Lo primero de la transacción: todo lo que se lea será del mismo instante, aunque alguien siga anotando. */
    Mono<Void> freeze();

    /** Los ajustes del espacio, y en {@code counts} cuántas cosas tiene sin contar lo borrado. */
    Mono<Map<String, Object>> describe(WorkspaceId workspaceId);

    /** Cada fila como un objeto JSON, sin los campos vacíos. */
    Flux<String> rows(WorkspaceId workspaceId, BackupTable table);

    /** Guarda las filas en el espacio y a nombre de quien carga. Falla con {@code BACKUP_INVALID} si la base no las admite. */
    Mono<Void> save(WorkspaceAccess access, BackupTable table, List<Map<String, Object>> rows);
}
