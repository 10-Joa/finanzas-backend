package com.finanzas.ledger.support;

import com.finanzas.ledger.application.port.out.BalanceQueryPort;
import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Flux;

/** Saldos ya calculados: el cálculo en sí es SQL y se valida contra PostgreSQL; aquí se prueba lo que la aplicación hace con ellos. */
public class FakeBalanceQuery implements BalanceQueryPort {

    private final List<AccountBalance> balances = new ArrayList<>();

    public void add(AccountBalance balance) {
        balances.add(balance);
    }

    @Override
    public Flux<AccountBalance> findBalances(WorkspaceId workspaceId) {
        return Flux.fromIterable(List.copyOf(balances));
    }
}
