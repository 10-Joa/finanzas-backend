package com.finanzas.ledger.application.port.in;

import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Mono;

/** Crea las categorías iniciales de un espacio. Es idempotente: si el espacio ya tuvo categorías alguna vez, no hace nada. */
public interface SeedDefaultCategoriesUseCase {

    /** Devuelve true si creó las categorías iniciales. */
    Mono<Boolean> seedFor(WorkspaceId workspaceId);

    /** Rellena todos los espacios que no tengan ninguna categoría. Devuelve cuántos rellenó. */
    Mono<Integer> seedAllMissing();
}
