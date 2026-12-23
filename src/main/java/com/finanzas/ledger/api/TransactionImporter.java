package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Registro de muchos movimientos de una vez, con las mismas reglas que {@code POST /transactions}. Rol mínimo: EDITOR.
 * Lee las cuentas, las categorías y los tipos de cambio una sola vez para todo el lote.
 */
public interface TransactionImporter {

    /** Comprueba cada movimiento sin guardar nada; un resultado por cada uno y en el mismo orden. */
    Mono<List<Check>> check(WorkspaceAccess access, List<NewTransaction> movements);

    /** Los guarda todos o ninguno y devuelve sus ids en el mismo orden. Debe ir dentro de una transacción. */
    Mono<List<UUID>> register(WorkspaceAccess access, List<NewTransaction> movements);

    /** Borra (lógicamente) los que sigan existiendo. */
    Mono<Void> delete(WorkspaceAccess access, List<UUID> transactionIds);

    /**
     * @param error     por qué no se puede registrar, o null si está bien
     * @param duplicate si el espacio ya tiene un movimiento con la misma fecha, monto y nota
     */
    record Check(String error, boolean duplicate) {
    }
}
