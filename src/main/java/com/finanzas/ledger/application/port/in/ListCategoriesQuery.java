package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Category;
import reactor.core.publisher.Flux;

/** Consultar categorías. Rol mínimo: VIEWER. */
public interface ListCategoriesQuery {

    /** {@code kind} opcional (INCOME o EXPENSE). Incluye las archivadas (con su marca) y nunca las borradas. */
    Flux<Category> list(WorkspaceAccess access, String kind);
}
