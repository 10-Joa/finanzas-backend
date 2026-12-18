package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.CardStatement;
import com.finanzas.ledger.domain.StatementPeriod;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface CardStatementRepository {

    /** Estados de la tarjeta, el más reciente primero. */
    Flux<CardStatement> findByAccount(WorkspaceId workspaceId, UUID accountId);

    Mono<CardStatement> find(WorkspaceId workspaceId, UUID accountId, StatementPeriod period);

    /** Inserta o actualiza el de ese mes (único por tarjeta y periodo). No toca la marca de pagado. */
    Mono<CardStatement> upsert(WorkspaceId workspaceId, CardStatement statement);
}
