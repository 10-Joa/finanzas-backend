package com.finanzas.installments.support;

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

/** Ledger de mentira: guarda lo que se registra, con sus cuentas y un tipo de cambio opcional. */
public class FakeInstallmentLedger implements LedgerFacade {

    public final UUID interestCategory = UUID.randomUUID();
    public final List<NewTransaction> movements = new ArrayList<>();
    public final List<String> deletedKeys = new ArrayList<>();
    public final List<String> keys = new ArrayList<>();
    public final List<UUID> deletedIds = new ArrayList<>();
    public final Map<UUID, RegisteredTransaction> registered = new HashMap<>();
    public BigDecimal exchangeRate;
    /** Tipo de cambio a la moneda base con el que queda cada movimiento. */
    public BigDecimal baseRate;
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
            keys.add(key);
            RegisteredTransaction saved = new RegisteredTransaction(UUID.randomUUID(), t.type(), t.status() == null ? "POSTED" : t.status(), t.date(), t.amount(), "PEN", baseRate, null, t.accountId(),
                    t.toAccountId(), t.toAmount(), t.categoryId(),
                    t.note(), t.projectId(), t.projectItemId(), access.userId().value(), Instant.EPOCH, 0);
            registered.put(saved.id(), saved);
            return saved;
        });
    }

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String key) {
        return registerTransaction(access, t, key);
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId) {
        return Mono.empty();
    }

    @Override
    public Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId) {
        return Mono.justOrEmpty(accounts.get(accountId));
    }

    @Override
    public Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date) {
        return Mono.justOrEmpty(exchangeRate);
    }

    @Override
    public Mono<UUID> expenseCategoryNamed(WorkspaceAccess access, String spanish, String english) {
        return spanish.equals("Intereses y comisiones") ? Mono.just(interestCategory) : Mono.empty();
    }

    @Override
    public Mono<RegisteredTransaction> findByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<Void> deleteByIdempotencyKey(WorkspaceAccess access, String idempotencyKey) {
        return Mono.fromRunnable(() -> deletedKeys.add(idempotencyKey));
    }

    @Override
    public Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId) {
        return Mono.fromRunnable(() -> deletedIds.add(transactionId));
    }

    @Override
    public Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId) {
        return Mono.justOrEmpty(registered.get(transactionId));
    }

    @Override
    public Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }
}
