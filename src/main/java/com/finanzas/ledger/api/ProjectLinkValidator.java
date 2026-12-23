package com.finanzas.ledger.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Lo implementa el módulo de proyectos: ledger no conoce sus reglas, y la base de datos solo comprueba que el proyecto y
 * el trabajo existan, no que el trabajo sea de ese proyecto ni que sigan sin borrar. Corre dentro de la transacción que
 * guarda el movimiento.
 */
public interface ProjectLinkValidator {

    /**
     * 400 si el proyecto o el trabajo no existen (o se borraron); 422 {@code ITEM_NOT_IN_PROJECT} si el trabajo es de otro.
     *
     * @param projectItemId puede ser null
     */
    Mono<Void> check(WorkspaceId workspaceId, UUID projectId, UUID projectItemId);
}
