package com.finanzas.ledger.application.port.out;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** ¿La categoría tiene movimientos (borrados incluidos)? */
public interface CategoryUsagePort {

    Mono<Boolean> hasTransactionsInCategory(WorkspaceId workspaceId, UUID categoryId);
}
