package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.Category;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Crear, editar y borrar categorías. Rol mínimo: EDITOR. */
public interface ManageCategoriesUseCase {

    Mono<Category> create(WorkspaceAccess access, CategoryCommand command);

    /** El tipo de una categoría con movimientos o subcategorías no se cambia (422 CATEGORY_KIND_MISMATCH). */
    Mono<Category> update(WorkspaceAccess access, UUID categoryId, CategoryCommand command);

    /** Borra también sus subcategorías; las que tienen movimientos quedan ARCHIVADAS en vez de desaparecer. */
    Mono<Void> delete(WorkspaceAccess access, UUID categoryId);
}
