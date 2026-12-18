package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.domain.CardStatement;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Estados de cuenta de una tarjeta: listar (VIEWER) y guardar el de un mes (EDITOR). Solo para tarjetas (422 NOT_A_CREDIT_CARD). */
public interface ManageStatementsUseCase {

    /** El más reciente primero. */
    Flux<CardStatement> list(WorkspaceAccess access, UUID accountId);

    /** Idempotente por mes: si ya existe se actualiza (conservando la marca de pagado). {@code period} es YYYY-MM. */
    Mono<CardStatement> upsert(WorkspaceAccess access, UUID accountId, String period, StatementCommand command);
}
