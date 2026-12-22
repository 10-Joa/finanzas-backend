package com.finanzas.ledger.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import reactor.core.publisher.Flux;

/** Saldo de cada cuenta activa del espacio. Rol mínimo: VIEWER. */
public interface GetAccountBalancesQuery {

    Flux<AccountBalanceView> balances(WorkspaceAccess access);
}
