package com.finanzas.ledger.application.port.out;

import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** ¿La cuenta tiene movimientos (como origen o destino, borrados incluidos)? */
public interface AccountUsagePort {

    Mono<Boolean> hasTransactions(WorkspaceId workspaceId, UUID accountId);
}
