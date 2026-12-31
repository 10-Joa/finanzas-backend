package com.finanzas.savings.support;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.api.ScheduledData;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Ledger de mentira: cuentas, un tipo de cambio opcional por moneda y las transferencias registradas. */
public class FakeSavingsLedger implements LedgerFacade {

    public final List<NewTransaction> movements = new ArrayList<>();
    public final Map<String, BigDecimal> rates = new HashMap<>();
    private final Map<UUID, AccountInfo> accounts = new HashMap<>();

    public UUID account(String currency, boolean card, boolean archived) {
        UUID id = UUID.randomUUID();
        accounts.put(id, new AccountInfo(id, Currency.getInstance(currency), card, archived));
        return id;
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String key) {
        return Mono.fromSupplier(() -> {
            movements.add(t);
            return new RegisteredTransaction(UUID.randomUUID(), t.type(), "POSTED", t.date(), t.amount(), "PEN", null, null,
                    t.accountId(), t.toAccountId(), t.toAmount(), null, t.note(), null, null, access.userId().value(), Instant.EPOCH, 0);
        });
    }

    @Override
    public Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId) {
        return Mono.justOrEmpty(accounts.get(accountId));
    }

    @Override
    public Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date) {
        return Mono.justOrEmpty(rates.get(from.getCurrencyCode() + to.getCurrencyCode()));
    }

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String key) {
        throw unused();
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID current) {
        throw unused();
    }

    @Override
    public Mono<UUID> expenseCategoryNamed(WorkspaceAccess access, String spanish, String english) {
        throw unused();
    }

    @Override
    public Mono<RegisteredTransaction> findByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        throw unused();
    }

    @Override
    public Mono<Void> deleteByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        throw unused();
    }

    @Override
    public Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId) {
        throw unused();
    }

    private static UnsupportedOperationException unused() {
        return new UnsupportedOperationException("El módulo de ahorro no lo usa");
    }

    @Override
    public Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }
}
