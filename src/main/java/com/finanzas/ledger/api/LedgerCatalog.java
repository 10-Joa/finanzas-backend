package com.finanzas.ledger.api;

import com.finanzas.identity.api.WorkspaceAccess;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Las cuentas y categorías del espacio (también las archivadas), para otros módulos. Rol mínimo: VIEWER. */
public interface LedgerCatalog {

    Flux<AccountName> accounts(WorkspaceAccess access);

    Flux<CategoryInfo> categories(WorkspaceAccess access);

    /** Vacío si no existe en el espacio. */
    Mono<CategoryInfo> findCategory(WorkspaceAccess access, UUID categoryId);
}
