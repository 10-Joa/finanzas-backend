package com.finanzas.recurring.support;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.ledger.api.ScheduledData;
import com.finanzas.shared.domain.ConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Ledger de mentira con la idempotencia de verdad: misma clave y cuerpo, el mismo movimiento; otro cuerpo, 409. */
public class FakeLedger implements LedgerFacade {

    private static UnsupportedOperationException unused() {
        return new UnsupportedOperationException("las reglas recurrentes no lo usan");
    }

    @Override
    public Mono<AccountInfo> findAccount(WorkspaceAccess access, UUID accountId) {
        throw unused();
    }

    @Override
    public Mono<BigDecimal> findExchangeRate(WorkspaceAccess access, Currency from, Currency to, LocalDate date) {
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

    public final Map<String, NewTransaction> byKey = new LinkedHashMap<>();
    public final List<WorkspaceAccess> authors = new ArrayList<>();
    public final Set<UUID> failingAccounts = new HashSet<>();
    public RuntimeException invalidReferences;
    public UUID keptCategory;

    public List<NewTransaction> movements() {
        return List.copyOf(byKey.values());
    }

    @Override
    public Mono<RegisteredTransaction> registerScheduled(WorkspaceAccess access, NewTransaction t, String key) {
        return Mono.defer(() -> {
            if (failingAccounts.contains(t.accountId())) {
                return Mono.error(new IllegalStateException("sin tipo de cambio"));
            }
            NewTransaction existing = byKey.putIfAbsent(key, t);
            if (existing != null && !existing.equals(t)) {
                return Mono.error(new ConflictException("IDEMPOTENCY_KEY_REUSED", "otro cuerpo"));
            }
            authors.add(access);
            return Mono.just(new RegisteredTransaction(UUID.randomUUID(), t.type(), t.status(), t.date(), t.amount(), "PEN", null, null, t.accountId(), t.toAccountId(), t.toAmount(), t.categoryId(),
                    t.note(), t.projectId(), t.projectItemId(), access.userId().value(), Instant.EPOCH, 0));
        });
    }

    @Override
    public Mono<Void> checkReferences(WorkspaceAccess access, String type, UUID accountId, UUID categoryId, UUID currentCategoryId) {
        keptCategory = currentCategoryId;
        return invalidReferences == null ? Mono.empty() : Mono.error(invalidReferences);
    }

    @Override
    public Mono<RegisteredTransaction> registerTransaction(WorkspaceAccess access, NewTransaction t, String key) {
        throw new UnsupportedOperationException("las reglas usan registerScheduled");
    }

    @Override
    public Flux<RegisteredTransaction> plannedExpensesOfProject(WorkspaceAccess access, UUID projectId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    @Override
    public Mono<Void> deleteTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }

    /** Cada aviso de que una regla cambió: antes y después. */
    public final List<List<ScheduledData>> updates = new ArrayList<>();
    public String updatedPrefix;

    @Override
    public Mono<Void> updateScheduled(WorkspaceAccess access, String keyPrefix, ScheduledData before, ScheduledData after) {
        updates.add(List.of(before, after));
        updatedPrefix = keyPrefix;
        return Mono.empty();
    }

    @Override
    public Mono<RegisteredTransaction> findTransaction(WorkspaceAccess access, UUID transactionId) {
        throw new UnsupportedOperationException("Este módulo no lo usa");
    }
}
