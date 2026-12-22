package com.finanzas.ledger.application.port.out;

import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.shared.domain.WorkspaceId;
import reactor.core.publisher.Flux;

public interface BalanceQueryPort {

    /**
     * Saldo de cada cuenta no borrada ni archivada, en el orden de creación: saldo inicial + ingresos − egresos −
     * transferencias salientes + transferencias entrantes, solo movimientos POSTED y no borrados. En una transferencia
     * entre monedas distintas entra {@code toAmount}; en la misma moneda entra {@code amount}.
     */
    Flux<AccountBalance> findBalances(WorkspaceId workspaceId);
}
