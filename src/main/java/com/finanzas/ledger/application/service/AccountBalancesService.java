package com.finanzas.ledger.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.ledger.application.port.in.AccountBalanceView;
import com.finanzas.ledger.application.port.in.GetAccountBalancesQuery;
import com.finanzas.ledger.application.port.out.BalanceQueryPort;
import com.finanzas.ledger.domain.AccountBalance;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
class AccountBalancesService implements GetAccountBalancesQuery {

    private final LedgerContext context;
    private final BalanceQueryPort balances;
    private final ExchangeRateLookup rates;

    AccountBalancesService(LedgerContext context, BalanceQueryPort balances, ExchangeRateLookup rates) {
        this.context = context;
        this.balances = balances;
        this.rates = rates;
    }

    /**
     * El saldo de cada cuenta y su equivalente en la moneda base con el último tipo de cambio guardado (hasta hoy).
     * Sin tipo de cambio para una moneda, {@code balanceBase} queda vacío en esas cuentas.
     */
    @Override
    public Flux<AccountBalanceView> balances(WorkspaceAccess access) {
        return Mono.defer(() -> Mono.just(RoleGuard.require(access, WorkspaceRole.VIEWER)))
                .flatMap(allowed -> context.forWorkspace(access.workspaceId()).flatMap(ctx ->
                        balances.findBalances(access.workspaceId()).collectList().flatMap(list ->
                                ratesFor(access.workspaceId(), list, ctx.base(), ctx.today()).map(rateByCurrency ->
                                        list.stream().map(b -> view(b, ctx.base(), rateByCurrency)).toList()))))
                .flatMapMany(Flux::fromIterable);
    }

    /** Una consulta por cada moneda distinta de la base (suele haber una o dos). */
    private Mono<Map<Currency, Optional<BigDecimal>>> ratesFor(WorkspaceId workspaceId, List<AccountBalance> list,
                                                              Currency base, LocalDate today) {
        Set<Currency> foreign = new LinkedHashSet<>();
        list.forEach(b -> {
            if (!b.balance().currency().equals(base)) {
                foreign.add(b.balance().currency());
            }
        });
        Mono<Map<Currency, Optional<BigDecimal>>> result = Mono.just(new HashMap<>());
        for (Currency currency : foreign) {
            result = result.flatMap(map -> rates.rate(workspaceId, currency, base, today).map(rate -> {
                map.put(currency, rate);
                return map;
            }));
        }
        return result;
    }

    private static AccountBalanceView view(AccountBalance b, Currency base, Map<Currency, Optional<BigDecimal>> rates) {
        if (b.balance().currency().equals(base)) {
            return new AccountBalanceView(b, b.balance());
        }
        Optional<BigDecimal> rate = rates.getOrDefault(b.balance().currency(), Optional.empty());
        return new AccountBalanceView(b, rate.map(r -> b.balance().convertTo(base, r)).orElse(null));
    }
}
