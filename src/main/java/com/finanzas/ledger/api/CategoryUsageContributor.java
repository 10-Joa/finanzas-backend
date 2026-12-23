package com.finanzas.ledger.api;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Como {@link AccountUsageContributor}, para categorías: un módulo dice si una categoría le sirve. Si alguno responde
 * true, al borrarla se archiva en vez de desaparecer y no se le puede cambiar el tipo, igual que si tuviera movimientos.
 */
public interface CategoryUsageContributor {

    Mono<Boolean> isCategoryInUse(WorkspaceId workspaceId, UUID categoryId);
}
